package kr.go.easy.contract.service;

import kr.go.easy.contract.domain.contract.Contract;
import kr.go.easy.contract.domain.contract.ContractRepository;
import kr.go.easy.contract.domain.contract.ParticipantRole;
import kr.go.easy.contract.domain.delivery.Delivery;
import kr.go.easy.contract.domain.delivery.DeliveryAttempt;
import kr.go.easy.contract.domain.delivery.DeliveryAttemptRepository;
import kr.go.easy.contract.domain.delivery.DeliveryRepository;
import kr.go.easy.contract.domain.invite.ContractInvite;
import kr.go.easy.contract.domain.invite.ContractInviteRepository;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.global.web.ConflictException;
import kr.go.easy.contract.global.web.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class WorkerInviteService {

    private final TenantRepository tenants;
    private final ContractRepository contracts;
    private final ContractInviteRepository invites;
    private final DeliveryRepository deliveries;
    private final DeliveryAttemptRepository attempts;
    private final NotificationSender notifications;
    private final SecureRandom random = new SecureRandom();

    public WorkerInviteService(TenantRepository tenants, ContractRepository contracts,
                               ContractInviteRepository invites, DeliveryRepository deliveries,
                               DeliveryAttemptRepository attempts, NotificationSender notifications) {
        this.tenants = tenants;
        this.contracts = contracts;
        this.invites = invites;
        this.deliveries = deliveries;
        this.attempts = attempts;
        this.notifications = notifications;
    }

    @Transactional
    public void inviteIfDirect(Contract contract) {
        Tenant tenant = tenants.findById(contract.getTenantId()).orElse(null);
        if (tenant == null || tenant.getNotificationType() != NotificationType.CORE_DIRECT) {
            return;
        }
        String rawToken = randomToken();
        invites.save(new ContractInvite(
                contract.getContractId(),
                "SIGNING",
                sha256(rawToken),
                Instant.now().plus(7, ChronoUnit.DAYS)
        ));
        String workerPhone = contract.participant(ParticipantRole.WORKER).getPhoneNumber();
        notifications.send(workerPhone, "[전자근로계약] 서명 요청이 도착했습니다. /portal/invite/" + rawToken);
    }

    @Transactional
    public void notifyDeliveryIfDirect(Contract contract, UUID deliveryId) {
        Tenant tenant = tenants.findById(contract.getTenantId()).orElse(null);
        if (tenant == null || tenant.getNotificationType() != NotificationType.CORE_DIRECT) {
            return;
        }
        String rawToken = randomToken();
        invites.save(new ContractInvite(
                contract.getContractId(),
                "DELIVERY",
                sha256(rawToken),
                Instant.now().plus(30, ChronoUnit.DAYS)
        ));
        Delivery delivery = deliveries.findById(deliveryId).orElse(null);
        if (delivery != null) {
            delivery.markNotified(Instant.now());
            deliveries.save(delivery);
            attempts.save(new DeliveryAttempt(deliveryId, "SMS_DELIVERY", "NOTIFIED", null));
        }
        String workerPhone = contract.participant(ParticipantRole.WORKER).getPhoneNumber();
        notifications.send(workerPhone, "[전자근로계약] 계약 체결이 완료되었습니다. 완료본 수령: /portal/delivery/" + rawToken);
    }

    @Transactional(readOnly = true)
    public ContractInvite require(String rawToken) {
        ContractInvite invite = invites.findByTokenHash(sha256(rawToken))
                .orElseThrow(() -> new NotFoundException("invite not found"));
        if (invite.getExpiresAt().isBefore(Instant.now())) {
            throw new NotFoundException("invite expired");
        }
        return invite;
    }

    @Transactional(readOnly = true)
    public ContractInvite requireForPurpose(String rawToken, String purpose) {
        ContractInvite invite = require(rawToken);
        if (!purpose.equals(invite.getPurpose())) {
            throw new NotFoundException("invite not found");
        }
        return invite;
    }

    @Transactional
    public void issueOtp(String rawToken) {
        ContractInvite invite = require(rawToken);
        Contract contract = contracts.findById(invite.getContractId())
                .orElseThrow(() -> new NotFoundException("contract not found"));
        String otp = String.format("%06d", random.nextInt(1_000_000));
        invite.assignOtpHash(sha256(otp));
        invites.save(invite);
        String workerPhone = contract.participant(ParticipantRole.WORKER).getPhoneNumber();
        notifications.send(workerPhone, "[전자근로계약] 본인확인 인증번호 [" + otp + "]");
    }

    @Transactional
    public ContractInvite verifyOtp(String rawToken, String otpCode) {
        ContractInvite invite = require(rawToken);
        if (invite.getOtpHash() == null || otpCode == null || !invite.getOtpHash().equals(sha256(otpCode.trim()))) {
            throw new ConflictException("invalid verification code");
        }
        invite.markVerified(Instant.now());
        return invites.save(invite);
    }

    private String randomToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
