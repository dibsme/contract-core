package kr.go.easy.contract.api.v1;

import jakarta.servlet.http.HttpServletRequest;
import kr.go.easy.contract.domain.delivery.Delivery;
import kr.go.easy.contract.service.DeliveryService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/deliveries")
public class DeliveryController {

    private final DeliveryService deliveries;

    public DeliveryController(DeliveryService deliveries) {
        this.deliveries = deliveries;
    }

    @GetMapping(value = "/{id}/file", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> file(HttpServletRequest request, @PathVariable UUID id) {
        byte[] content = deliveries.file((String) request.getAttribute("tenantId"), id);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .body(content);
    }

    @PostMapping("/{id}/receipt")
    Map<String, Object> receipt(HttpServletRequest request, @PathVariable UUID id) {
        Delivery delivery = deliveries.confirmReceipt((String) request.getAttribute("tenantId"), id);
        return Map.of(
                "deliveryId", delivery.getDeliveryId().toString(),
                "status", delivery.getStatus(),
                "receivedAt", delivery.getReceivedAt().toString()
        );
    }
}
