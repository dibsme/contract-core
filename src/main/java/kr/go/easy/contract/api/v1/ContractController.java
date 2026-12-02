package kr.go.easy.contract.api.v1;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.delivery.Delivery;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.global.web.NotFoundException;
import kr.go.easy.contract.service.ContractEngine;
import kr.go.easy.contract.service.ContractPreviewView;
import kr.go.easy.contract.service.ContractView;
import kr.go.easy.contract.service.CreateContractCommand;
import kr.go.easy.contract.service.WorkerAddressView;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/contracts")
public class ContractController {

    private final ContractEngine engine;
    private final ContractRepository contracts;
    private final DeliveryRepository deliveries;

    public ContractController(ContractEngine engine, ContractRepository contracts, DeliveryRepository deliveries) {
        this.engine = engine;
        this.contracts = contracts;
        this.deliveries = deliveries;
    }

    @PostMapping
    ContractView create(HttpServletRequest request, @Valid @RequestBody ContractRequest body) {
        return engine.create(tenant(request), command(body));
    }

    @PatchMapping("/{id}")
    ContractView update(HttpServletRequest request, @PathVariable UUID id, @Valid @RequestBody ContractRequest body) {
        if (body.expectedVersion() == null) {
            throw new IllegalArgumentException("expectedVersion required");
        }
        return engine.update(tenant(request), id, body.expectedVersion(), command(body));
    }

    @GetMapping("/{id}")
    ContractView get(HttpServletRequest request, @PathVariable UUID id) {
        Contract contract = contracts.findByIdAndTenantId(id, tenant(request))
                .orElseThrow(() -> new NotFoundException("contract not found"));
        UUID deliveryId = deliveries.findByContractId(id).map(Delivery::getDeliveryId).orElse(null);
        return new ContractView(contract.getContractId(), contract.getStatus(), contract.getVersion(),
                contract.getRejectReason(), contract.getModusignDocumentId(), deliveryId);
    }

    @GetMapping("/{id}/preview")
    ContractPreviewView preview(HttpServletRequest request, @PathVariable UUID id) {
        return engine.preview(tenant(request), id);
    }

    @GetMapping("/{id}/worker-address")
    WorkerAddressView workerAddress(HttpServletRequest request, @PathVariable UUID id) {
        return engine.workerAddress(tenant(request), id);
    }

    @PostMapping("/{id}/employer-sign")
    ContractView signEmployer(HttpServletRequest request, @PathVariable UUID id,
                              @RequestBody(required = false) EmployerSignRequest body) {
        String signatureData = body == null ? null : body.signatureData();
        return engine.signEmployer(tenant(request), id, signatureData);
    }

    @PostMapping("/{id}/dispatch")
    ContractView dispatch(HttpServletRequest request, @PathVariable UUID id,
                          @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key required");
        }
        return engine.dispatch(tenant(request), id, idempotencyKey);
    }

    @PostMapping("/{id}/signing-link")
    ResponseEntity<Map<String, String>> signingLink(HttpServletRequest request, @PathVariable UUID id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("url", engine.workerSigningLink(tenant(request), id)));
    }

    @PostMapping("/{id}/cancel")
    ContractView cancel(HttpServletRequest request, @PathVariable UUID id) {
        return engine.cancel(tenant(request), id);
    }

    @PostMapping("/{id}/duplicate")
    ContractView duplicate(HttpServletRequest request, @PathVariable UUID id) {
        return engine.duplicate(tenant(request), id);
    }

    private CreateContractCommand command(ContractRequest body) {
        return new CreateContractCommand(body.contractType(), body.title(), body.contractDataJson(),
                body.externalReferenceId(), body.employerName(), body.employerPhone(), body.workerName(), body.workerPhone());
    }

    private String tenant(HttpServletRequest request) {
        return (String) request.getAttribute("tenantId");
    }
}
