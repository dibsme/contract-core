package kr.go.easy.contract.portal;

import jakarta.servlet.http.HttpSession;
import kr.go.easy.contract.domain.attachment.SupportingDocumentRepository;
import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.contract.ContractStatus;
import kr.go.easy.contract.domain.contract.ParticipantRole;
import kr.go.easy.contract.domain.contract.SigningStatus;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.global.web.NotFoundException;
import kr.go.easy.contract.service.ContractEngine;
import kr.go.easy.contract.service.CreateContractCommand;
import kr.go.easy.contract.service.DispatchSupport;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@Controller
public class PortalController {

    private final TenantRepository tenants;
    private final ContractRepository contracts;
    private final DeliveryRepository deliveries;
    private final SupportingDocumentRepository attachmentsRepo;
    private final ContractEngine engine;
    private final DispatchSupport dispatchSupport;

    public PortalController(TenantRepository tenants,
                            ContractRepository contracts,
                            DeliveryRepository deliveries,
                            SupportingDocumentRepository attachmentsRepo,
                            ContractEngine engine,
                            DispatchSupport dispatchSupport) {
        this.tenants = tenants;
        this.contracts = contracts;
        this.deliveries = deliveries;
        this.attachmentsRepo = attachmentsRepo;
        this.engine = engine;
        this.dispatchSupport = dispatchSupport;
    }

    @GetMapping("/portal/login")
    public String loginForm() {
        return "portal/login";
    }

    @PostMapping("/portal/login")
    public String login(@RequestParam String apiKey, HttpSession session) {
        Tenant tenant = tenants.findByApiKey(apiKey)
                .filter(Tenant::isActive)
                .orElseThrow(() -> new NotFoundException("tenant not found"));
        session.setAttribute("tenantId", tenant.getTenantId());
        return "redirect:/portal/contracts";
    }

    @GetMapping("/portal/contracts")
    public String list(HttpSession session, Model model) {
        String tenantId = tenant(session);
        model.addAttribute("contracts", contracts.findByTenantIdOrderByCreatedAtDesc(tenantId));
        return "portal/list";
    }

    @GetMapping("/portal/contracts/new")
    public String createForm(HttpSession session) {
        tenant(session);
        return "portal/form";
    }

    @PostMapping("/portal/contracts")
    public String create(HttpSession session,
                         @RequestParam String contractType,
                         @RequestParam String title,
                         @RequestParam(defaultValue = "{}") String contractDataJson,
                         @RequestParam String employerName,
                         @RequestParam String employerPhone,
                         @RequestParam String workerName,
                         @RequestParam String workerPhone) {
        var view = engine.create(tenant(session), new CreateContractCommand(
                contractType, title, contractDataJson, null,
                employerName, employerPhone, workerName, workerPhone));
        return "redirect:/portal/contracts/" + view.contractId();
    }

    @GetMapping("/portal/contracts/{id}")
    public String detail(HttpSession session, @PathVariable UUID id, Model model) {
        Contract contract = require(tenant(session), id);
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow();
        model.addAttribute("contract", contract);
        model.addAttribute("employerSigned", contract.participant(ParticipantRole.EMPLOYER).getSigningStatus() == SigningStatus.SIGNED);
        model.addAttribute("iframeAllowed", tenant.isIframeAllowed());
        model.addAttribute("attachments", attachmentsRepo.findByContractIdOrderByCreatedAtAsc(id));
        model.addAttribute("delivery", deliveries.findByContractId(id).orElse(null));
        if (contract.getStatus() == ContractStatus.WAITING_WORKER) {
            model.addAttribute("signingUrl", engine.workerSigningLink(contract.getTenantId(), id));
        }
        return "portal/detail";
    }

    @PostMapping("/portal/contracts/{id}/employer-sign")
    public String sign(HttpSession session, @PathVariable UUID id, @RequestParam String signatureData) {
        engine.signEmployer(tenant(session), id, signatureData);
        return "redirect:/portal/contracts/" + id;
    }

    @PostMapping("/portal/contracts/{id}/attachments")
    public String attach(HttpSession session, @PathVariable UUID id, @RequestParam MultipartFile file) throws Exception {
        require(tenant(session), id);
        dispatchSupport.store(id, file.getOriginalFilename(), file.getBytes());
        return "redirect:/portal/contracts/" + id;
    }

    @PostMapping("/portal/contracts/{id}/dispatch")
    public String dispatch(HttpSession session, @PathVariable UUID id) {
        engine.dispatch(tenant(session), id, UUID.randomUUID().toString());
        return "redirect:/portal/contracts/" + id;
    }

    @PostMapping("/portal/contracts/{id}/duplicate")
    public String duplicate(HttpSession session, @PathVariable UUID id) {
        var view = engine.duplicate(tenant(session), id);
        return "redirect:/portal/contracts/" + view.contractId();
    }

    @PostMapping("/portal/contracts/{id}/cancel")
    public String cancel(HttpSession session, @PathVariable UUID id) {
        engine.cancel(tenant(session), id);
        return "redirect:/portal/contracts/" + id;
    }

    private String tenant(HttpSession session) {
        Object tenantId = session.getAttribute("tenantId");
        if (tenantId == null) {
            throw new NotFoundException("login required");
        }
        return tenantId.toString();
    }

    private Contract require(String tenantId, UUID id) {
        return contracts.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NotFoundException("contract not found"));
    }
}
