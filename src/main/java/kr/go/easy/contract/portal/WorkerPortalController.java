package kr.go.easy.contract.portal;

import jakarta.servlet.http.HttpSession;
import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.contract.ContractStatus;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.domain.invite.ContractInvite;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.global.web.NotFoundException;
import kr.go.easy.contract.service.ContractEngine;
import kr.go.easy.contract.service.DeliveryService;
import kr.go.easy.contract.service.WorkerInviteService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

@Controller
public class WorkerPortalController {

    private static final String SESSION_VERIFIED_INVITE = "verifiedInviteId";

    private final WorkerInviteService invites;
    private final ContractRepository contracts;
    private final TenantRepository tenants;
    private final DeliveryRepository deliveries;
    private final ContractEngine engine;
    private final DeliveryService deliveryService;

    public WorkerPortalController(WorkerInviteService invites,
                                  ContractRepository contracts,
                                  TenantRepository tenants,
                                  DeliveryRepository deliveries,
                                  ContractEngine engine,
                                  DeliveryService deliveryService) {
        this.invites = invites;
        this.contracts = contracts;
        this.tenants = tenants;
        this.deliveries = deliveries;
        this.engine = engine;
        this.deliveryService = deliveryService;
    }

    @GetMapping("/portal/invite/{token}")
    public String invite(@PathVariable String token, HttpSession session, Model model) {
        ContractInvite invite = invites.requireForPurpose(token, "SIGNING");
        Contract contract = contracts.findById(invite.getContractId())
                .orElseThrow(() -> new NotFoundException("contract not found"));
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow();
        boolean verified = isVerified(session, invite);
        model.addAttribute("token", token);
        model.addAttribute("contract", contract);
        model.addAttribute("verified", verified);
        model.addAttribute("iframeAllowed", tenant.isIframeAllowed());
        if (verified && contract.getStatus() == ContractStatus.WAITING_WORKER) {
            model.addAttribute("signingUrl", engine.workerSigningLink(contract.getTenantId(), contract.getContractId()));
        }
        return "portal/invite";
    }

    @PostMapping("/portal/invite/{token}/otp")
    public String issueSigningOtp(@PathVariable String token) {
        invites.requireForPurpose(token, "SIGNING");
        invites.issueOtp(token);
        return "redirect:/portal/invite/" + token;
    }

    @PostMapping("/portal/invite/{token}/verify")
    public String verifySigningOtp(@PathVariable String token, @RequestParam String otp, HttpSession session) {
        ContractInvite invite = invites.requireForPurpose(token, "SIGNING");
        invites.verifyOtp(token, otp);
        session.setAttribute(SESSION_VERIFIED_INVITE, invite.getInviteId().toString());
        return "redirect:/portal/invite/" + token;
    }

    @GetMapping("/portal/delivery/{token}")
    public String delivery(@PathVariable String token, HttpSession session, Model model) {
        ContractInvite invite = invites.requireForPurpose(token, "DELIVERY");
        Contract contract = contracts.findById(invite.getContractId())
                .orElseThrow(() -> new NotFoundException("contract not found"));
        boolean verified = isVerified(session, invite);
        model.addAttribute("token", token);
        model.addAttribute("contract", contract);
        model.addAttribute("verified", verified);
        model.addAttribute("delivery", deliveries.findByContractId(contract.getContractId()).orElse(null));
        return "portal/delivery";
    }

    @PostMapping("/portal/delivery/{token}/otp")
    public String issueDeliveryOtp(@PathVariable String token) {
        invites.requireForPurpose(token, "DELIVERY");
        invites.issueOtp(token);
        return "redirect:/portal/delivery/" + token;
    }

    @PostMapping("/portal/delivery/{token}/verify")
    public String verifyDeliveryOtp(@PathVariable String token, @RequestParam String otp, HttpSession session) {
        ContractInvite invite = invites.requireForPurpose(token, "DELIVERY");
        invites.verifyOtp(token, otp);
        session.setAttribute(SESSION_VERIFIED_INVITE, invite.getInviteId().toString());
        return "redirect:/portal/delivery/" + token;
    }

    @GetMapping(value = "/portal/delivery/{token}/file", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPdf(@PathVariable String token, HttpSession session) {
        ContractInvite invite = requireVerified(token, "DELIVERY", session);
        byte[] content = deliveryService.fileForWorkerPortal(invite.getContractId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .body(content);
    }

    @PostMapping("/portal/delivery/{token}/receipt")
    public String confirmReceipt(@PathVariable String token, HttpSession session) {
        ContractInvite invite = requireVerified(token, "DELIVERY", session);
        deliveryService.confirmReceiptForWorkerPortal(invite.getContractId());
        return "redirect:/portal/delivery/" + token;
    }

    private ContractInvite requireVerified(String token, String purpose, HttpSession session) {
        ContractInvite invite = invites.requireForPurpose(token, purpose);
        if (!isVerified(session, invite)) {
            throw new NotFoundException("verification required");
        }
        return invite;
    }

    private boolean isVerified(HttpSession session, ContractInvite invite) {
        Object attr = session.getAttribute(SESSION_VERIFIED_INVITE);
        return attr != null && invite.getInviteId().equals(UUID.fromString(attr.toString()));
    }
}
