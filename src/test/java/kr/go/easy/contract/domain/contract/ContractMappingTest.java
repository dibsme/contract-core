package kr.go.easy.contract.domain.contract;

import kr.go.easy.contract.EasyContractCoreApplication;
import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(EasyContractCoreApplication.class)
class ContractMappingTest {
    @Autowired ContractRepository contracts;
    @Autowired TenantRepository tenants;

    @Test
    void savesDraftWithEmployerThenWorkerAndNullWorkerAddress() {
        Tenant tenant = new Tenant("GWD", "강원", NotificationType.PORTAL_DELEGATED, "test-key");
        tenants.save(tenant);

        Contract contract = Contract.draft(tenant.getTenantId(), "05", "단시간 계약", "{}");
        contract.addParticipant(ParticipantRole.EMPLOYER, 1, "김고용", "01011112222");
        contract.addParticipant(ParticipantRole.WORKER, 2, "이근로", "01033334444");
        contracts.saveAndFlush(contract);

        Contract found = contracts.findByIdAndTenantId(contract.getContractId(), "GWD").orElseThrow();
        assertThat(found.getStatus()).isEqualTo(ContractStatus.DRAFT);
        assertThat(found.getParticipants()).extracting(ContractParticipant::getRole)
                .containsExactly(ParticipantRole.EMPLOYER, ParticipantRole.WORKER);
        assertThat(found.getParticipants().get(1).getExtractedAddress()).isNull();
    }
}
