package kr.go.easy.contract.modusign;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class ModusignRequestMapper {

    private final ObjectMapper objectMapper;

    public ModusignRequestMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String toJson(CreateDocument command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("templateId", command.templateId());
        payload.put("title", command.title());
        payload.put("participants", command.participants());
        Map<String, String> inputs = new LinkedHashMap<>();
        if (command.requesterInputs() != null) {
            command.requesterInputs().forEach((k, v) -> {
                if (!"workerAddress".equals(k) && !"workerAddressDetail".equals(k)) {
                    inputs.put(k, v);
                }
            });
        }
        payload.put("requesterInputs", inputs);
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("failed to serialize modusign request", exception);
        }
    }
}
