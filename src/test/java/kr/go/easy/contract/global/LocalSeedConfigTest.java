package kr.go.easy.contract.global;

import kr.go.easy.contract.domain.tenant.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("local")
class LocalSeedConfigTest {

    @Autowired TenantRepository tenants;

    @Test
    void seedsGwdAndStandaloneTenantsInLocalProfile() {
        assertThat(tenants.findById("GWD")).isPresent();
        assertThat(tenants.findById("STANDALONE")).isPresent();
    }
}
