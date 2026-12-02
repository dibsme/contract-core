package kr.go.easy.contract.modusign;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ModusignRequestMapperTest {
    ObjectMapper mapper = new ObjectMapper();
    ModusignRequestMapper requestMapper = new ModusignRequestMapper(mapper);

    @Test
    void mapsEmployerPreSignedAndWorkerAddressAsParticipantField() throws Exception {
        CreateDocument cmd = new CreateDocument(
                "idem-1",
                "tpl-05",
                "단시간근로계약서",
                List.of(
                        new CreateDocument.ParticipantBind("EMPLOYER", 1, "김고용", "01011112222", true, "data:image/png;base64,AAA"),
                        new CreateDocument.ParticipantBind("WORKER", 2, "이근로", "01033334444", false, null)
                ),
                Map.of("hourlyWage", "10500", "workerAddress", "should-be-stripped")
        );
        JsonNode root = mapper.readTree(requestMapper.toJson(cmd));
        assertThat(root.path("participants").get(0).path("role").asText()).isEqualTo("EMPLOYER");
        assertThat(root.path("participants").get(0).path("signingOrder").asInt()).isEqualTo(1);
        assertThat(root.path("participants").get(0).path("alreadySigned").asBoolean()).isTrue();
        assertThat(root.path("participants").get(0).path("signatureData").asText()).isEqualTo("data:image/png;base64,AAA");
        assertThat(root.path("participants").get(1).path("role").asText()).isEqualTo("WORKER");
        assertThat(root.path("participants").get(1).path("signingOrder").asInt()).isEqualTo(2);
        assertThat(root.path("requesterInputs").has("workerAddress")).isFalse();
    }
}
