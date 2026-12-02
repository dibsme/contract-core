package kr.go.easy.contract.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractHistory;
import kr.go.easy.contract.domain.contract.ContractHistoryRepository;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.contract.ContractStatus;
import kr.go.easy.contract.domain.contract.ParticipantRole;
import kr.go.easy.contract.domain.contract.SigningStatus;
import kr.go.easy.contract.domain.delivery.Delivery;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.global.crypto.AesEncryptor;
import kr.go.easy.contract.global.web.ConflictException;
import kr.go.easy.contract.global.web.NotFoundException;
import kr.go.easy.contract.modusign.CreateDocument;
import kr.go.easy.contract.modusign.ModusignClient;
import kr.go.easy.contract.modusign.ModusignDocument;
import kr.go.easy.contract.modusign.ParticipantField;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ContractEngine {

    private final ContractRepository contracts;
    private final ContractHistoryRepository histories;
    private final DeliveryRepository deliveries;
    private final ModusignClient modusignClient;
    private final AesEncryptor aesEncryptor;
    private final OutboxWriter outbox;
    private final DeliveryService deliveryService;
    private final DispatchSupport dispatchSupport;
    private final WorkerInviteService invites;
    private final ObjectMapper objectMapper;

    public ContractEngine(ContractRepository contracts,
                          ContractHistoryRepository histories,
                          DeliveryRepository deliveries,
                          ModusignClient modusignClient,
                          AesEncryptor aesEncryptor,
                          OutboxWriter outbox,
                          DeliveryService deliveryService,
                          DispatchSupport dispatchSupport,
                          WorkerInviteService invites,
                          ObjectMapper objectMapper) {
        this.contracts = contracts;
        this.histories = histories;
        this.deliveries = deliveries;
        this.modusignClient = modusignClient;
        this.aesEncryptor = aesEncryptor;
        this.outbox = outbox;
        this.deliveryService = deliveryService;
        this.dispatchSupport = dispatchSupport;
        this.invites = invites;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ContractView create(String tenantId, CreateContractCommand command) {
        Contract contract = Contract.draft(tenantId, command.contractType(), command.title(), command.contractDataJson());
        contract.assignExternalReference(command.externalReferenceId());
        contract.addParticipant(ParticipantRole.EMPLOYER, 1, command.employerName(), command.employerPhone());
        contract.addParticipant(ParticipantRole.WORKER, 2, command.workerName(), command.workerPhone());
        contracts.save(contract);
        histories.save(ContractHistory.of(contract.getContractId(), "CREATED", null));
        return view(contract);
    }

    @Transactional
    public ContractView update(String tenantId, UUID contractId, long expectedVersion, CreateContractCommand command) {
        Contract contract = load(tenantId, contractId);
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new ConflictException("draft only");
        }
        if (contract.getVersion() != expectedVersion) {
            throw new ConflictException("version conflict");
        }
        contract.replaceDraft(command.contractType(), command.title(), command.contractDataJson(),
                command.externalReferenceId(), command.employerName(), command.employerPhone(),
                command.workerName(), command.workerPhone());
        return view(contract);
    }

    @Transactional
    public ContractView signEmployer(String tenantId, UUID contractId, String signatureData) {
        if (signatureData == null || signatureData.isBlank()) {
            throw new IllegalArgumentException("employer signatureData required");
        }
        Contract contract = load(tenantId, contractId);
        if (contract.getStatus() != ContractStatus.DRAFT
                || contract.participant(ParticipantRole.EMPLOYER).getSigningStatus() != SigningStatus.WAITING) {
            throw new ConflictException("employer cannot sign");
        }
        contract.markEmployerSigned(Instant.now(), signatureData.trim());
        histories.save(ContractHistory.of(contract.getContractId(), "EMPLOYER_SIGNED", null));
        return view(contract);
    }

    @Transactional
    public ContractView dispatch(String tenantId, UUID contractId, String idempotencyKey) {
        Contract contract = load(tenantId, contractId);
        if (idempotencyKey.equals(contract.getDispatchIdempotencyKey()) && contract.getModusignDocumentId() != null) {
            return view(contract);
        }
        if (contract.getStatus() != ContractStatus.DRAFT
                || contract.participant(ParticipantRole.EMPLOYER).getSigningStatus() != SigningStatus.SIGNED) {
            throw new ConflictException("employer signature required");
        }
        dispatchSupport.requireYouthAttachment(contract);
        String templateId = dispatchSupport.templateId(contract);
        contract.markDispatching(idempotencyKey);
        contracts.saveAndFlush(contract);
        try {
            var employer = contract.participant(ParticipantRole.EMPLOYER);
            var worker = contract.participant(ParticipantRole.WORKER);
            ModusignDocument document = modusignClient.create(new CreateDocument(
                    idempotencyKey,
                    templateId,
                    contract.getTitle(),
                    List.of(
                            new CreateDocument.ParticipantBind("EMPLOYER", 1,
                                    employer.getName(), employer.getPhoneNumber(), true, employer.getSignatureData()),
                            new CreateDocument.ParticipantBind("WORKER", 2,
                                    worker.getName(), worker.getPhoneNumber(), false, null)
                    ),
                    requesterInputs(contract.getContractDataJson())
            ));
            String employerProviderId = providerId(document, "EMPLOYER");
            String workerProviderId = providerId(document, "WORKER");
            contract.markWaitingWorker(document.documentId(), employerProviderId, workerProviderId);
            histories.save(ContractHistory.of(contract.getContractId(), "DISPATCHED", null));
            outbox.enqueue(contract.getTenantId(), contract.getContractId(), "CONTRACT_CREATED", reference(contract));
            invites.inviteIfDirect(contract);
            return view(contract);
        } catch (RuntimeException exception) {
            contract.revertToDraft();
            histories.save(ContractHistory.of(contract.getContractId(), "DISPATCH_FAILED", exception.getClass().getSimpleName()));
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public String workerSigningLink(String tenantId, UUID contractId) {
        Contract contract = load(tenantId, contractId);
        if (contract.getStatus() != ContractStatus.WAITING_WORKER) {
            throw new ConflictException("worker turn has not started");
        }
        return modusignClient.signingUrl(contract.getModusignDocumentId(),
                contract.participant(ParticipantRole.WORKER).getProviderParticipantId());
    }

    @Transactional(readOnly = true)
    public ContractPreviewView preview(String tenantId, UUID contractId) {
        Contract contract = load(tenantId, contractId);
        Delivery delivery = deliveries.findByContractId(contractId).orElse(null);
        return new ContractPreviewView(
                contract.getContractId(),
                contract.getContractType(),
                contract.getTitle(),
                contract.getStatus(),
                contract.participant(ParticipantRole.EMPLOYER).getName(),
                contract.participant(ParticipantRole.EMPLOYER).getSigningStatus(),
                contract.participant(ParticipantRole.WORKER).getName(),
                contract.participant(ParticipantRole.WORKER).getSigningStatus(),
                contract.getContractDataJson(),
                contract.getRejectReason(),
                delivery != null ? delivery.getDeliveryId() : null,
                delivery != null ? delivery.getStatus() : null
        );
    }

    @Transactional(readOnly = true)
    public WorkerAddressView workerAddress(String tenantId, UUID contractId) {
        Contract contract = load(tenantId, contractId);
        if (contract.getStatus() != ContractStatus.COMPLETED) {
            throw new ConflictException("contract is not completed");
        }
        var worker = contract.participant(ParticipantRole.WORKER);
        return new WorkerAddressView(
                aesEncryptor.decrypt(worker.getExtractedAddress()),
                aesEncryptor.decrypt(worker.getExtractedAddressDetail())
        );
    }

    @Transactional
    public ContractView cancel(String tenantId, UUID contractId) {
        Contract contract = load(tenantId, contractId);
        if (contract.getStatus() != ContractStatus.DRAFT && contract.getStatus() != ContractStatus.WAITING_WORKER) {
            throw new ConflictException("cannot cancel");
        }
        if (contract.getStatus() == ContractStatus.WAITING_WORKER) {
            modusignClient.cancel(contract.getModusignDocumentId());
        }
        contract.cancel();
        histories.save(ContractHistory.of(contract.getContractId(), "CANCELED", null));
        outbox.enqueue(contract.getTenantId(), contract.getContractId(), "CONTRACT_CANCELED", reference(contract));
        return view(contract);
    }

    @Transactional
    public ContractView duplicate(String tenantId, UUID contractId) {
        Contract source = load(tenantId, contractId);
        if (source.getStatus() != ContractStatus.REJECTED) {
            throw new ConflictException("only rejected contracts can be duplicated");
        }
        Contract copy = Contract.draft(tenantId, source.getContractType(), source.getTitle(), source.getContractDataJson());
        copy.copiedFrom(source.getContractId());
        copy.assignExternalReference(source.getExternalReferenceId());
        copy.assignWorkplace(source.getWorkplaceId());
        copy.addParticipant(ParticipantRole.EMPLOYER, 1,
                source.participant(ParticipantRole.EMPLOYER).getName(),
                source.participant(ParticipantRole.EMPLOYER).getPhoneNumber());
        copy.addParticipant(ParticipantRole.WORKER, 2,
                source.participant(ParticipantRole.WORKER).getName(),
                source.participant(ParticipantRole.WORKER).getPhoneNumber());
        contracts.save(copy);
        histories.save(ContractHistory.of(copy.getContractId(), "DUPLICATED", null));
        return view(copy);
    }

    @Transactional
    public void onProviderEvent(String documentId) {
        Contract contract = contracts.findByModusignDocumentId(documentId)
                .orElseThrow(() -> new NotFoundException("contract not found"));
        if (contract.getStatus() != ContractStatus.WAITING_WORKER) {
            return;
        }
        ModusignDocument document = modusignClient.get(documentId);
        if ("COMPLETED".equals(document.status())) {
            String address = field(documentId, "workerAddress");
            String detail = field(documentId, "workerAddressDetail");
            contract.completeWorker(aesEncryptor.encrypt(address), aesEncryptor.encrypt(detail), Instant.now());
            histories.save(ContractHistory.of(contract.getContractId(), "COMPLETED", null));
            UUID deliveryId = null;
            try {
                deliveryId = deliveryService.archiveCompleted(contract.getContractId());
            } catch (RuntimeException exception) {
                histories.save(ContractHistory.of(contract.getContractId(), "ARCHIVE_FAILED", exception.getClass().getSimpleName()));
            }
            Map<String, Object> completed = reference(contract);
            if (deliveryId != null) {
                completed.put("deliveryId", deliveryId.toString());
            }
            outbox.enqueue(contract.getTenantId(), contract.getContractId(), "CONTRACT_COMPLETED", completed);
            Map<String, Object> addressEvent = reference(contract);
            if (address != null) {
                addressEvent.put("workerAddress", address);
            }
            if (detail != null) {
                addressEvent.put("workerAddressDetail", detail);
            }
            outbox.enqueue(contract.getTenantId(), contract.getContractId(), "WORKER_ADDRESS_SYNCED", addressEvent);
            if (deliveryId != null) {
                invites.notifyDeliveryIfDirect(contract, deliveryId);
            }
            return;
        }
        if ("ABORTED".equals(document.status())) {
            contract.reject(document.abortMessage());
            histories.save(ContractHistory.of(contract.getContractId(), "REJECTED", null));
            Map<String, Object> rejected = reference(contract);
            if (document.abortMessage() != null) {
                rejected.put("rejectReason", document.abortMessage());
            }
            outbox.enqueue(contract.getTenantId(), contract.getContractId(), "CONTRACT_REJECTED", rejected);
        }
    }

    private Map<String, String> requesterInputs(String contractDataJson) {
        if (contractDataJson == null || contractDataJson.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(contractDataJson, new TypeReference<>() {});
            Map<String, String> inputs = new LinkedHashMap<>();
            parsed.forEach((k, v) -> {
                if (v != null && !"workerAddress".equals(k) && !"workerAddressDetail".equals(k)) {
                    inputs.put(k, String.valueOf(v));
                }
            });
            return inputs;
        } catch (Exception exception) {
            return Map.of();
        }
    }

    private String field(String documentId, String label) {
        return modusignClient.participantFields(documentId).stream()
                .filter(field -> label.equals(field.dataLabel()))
                .map(ParticipantField::value)
                .findFirst()
                .orElse(null);
    }

    private String providerId(ModusignDocument document, String role) {
        return document.participants().stream()
                .filter(participant -> role.equals(participant.role()))
                .map(ModusignDocument.ProviderParticipant::providerParticipantId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("missing provider participant " + role));
    }

    private Contract load(String tenantId, UUID contractId) {
        return contracts.findByIdAndTenantId(contractId, tenantId)
                .orElseThrow(() -> new NotFoundException("contract not found"));
    }

    private ContractView view(Contract contract) {
        UUID deliveryId = deliveries.findByContractId(contract.getContractId())
                .map(Delivery::getDeliveryId)
                .orElse(null);
        return new ContractView(contract.getContractId(), contract.getStatus(), contract.getVersion(),
                contract.getRejectReason(), contract.getModusignDocumentId(), deliveryId);
    }

    private Map<String, Object> reference(Contract contract) {
        Map<String, Object> extra = new LinkedHashMap<>();
        if (contract.getExternalReferenceId() != null) {
            extra.put("externalReferenceId", contract.getExternalReferenceId());
        }
        return extra;
    }
}
