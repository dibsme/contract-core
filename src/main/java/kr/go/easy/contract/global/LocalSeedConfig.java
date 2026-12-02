package kr.go.easy.contract.global;

import kr.go.easy.contract.domain.tenant.NotificationType;
import kr.go.easy.contract.domain.tenant.Tenant;
import kr.go.easy.contract.domain.tenant.TenantRepository;
import kr.go.easy.contract.domain.tenant.Workplace;
import kr.go.easy.contract.domain.tenant.WorkplaceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class LocalSeedConfig implements ApplicationRunner {

    private final TenantRepository tenants;
    private final WorkplaceRepository workplaces;
    private final String gwdApiKey;
    private final String gwdWebhookUrl;
    private final String gwdWebhookSecret;

    public LocalSeedConfig(TenantRepository tenants,
                           WorkplaceRepository workplaces,
                           @Value("${contract.seed.gwd-api-key:local-gwd-api-key}") String gwdApiKey,
                           @Value("${contract.seed.gwd-webhook-url:http://localhost:8080/api/benefits/labor/core-webhook}") String gwdWebhookUrl,
                           @Value("${contract.seed.gwd-webhook-secret:local-gwd-webhook-secret}") String gwdWebhookSecret) {
        this.tenants = tenants;
        this.workplaces = workplaces;
        this.gwdApiKey = gwdApiKey;
        this.gwdWebhookUrl = gwdWebhookUrl;
        this.gwdWebhookSecret = gwdWebhookSecret;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tenants.existsById("GWD")) {
            Tenant gwd = new Tenant("GWD", "강원혜택이지", NotificationType.PORTAL_DELEGATED, gwdApiKey);
            gwd.configureWebhook(gwdWebhookUrl, gwdWebhookSecret);
            tenants.save(gwd);
        }
        if (!tenants.existsById("STANDALONE")) {
            Tenant standalone = new Tenant("STANDALONE", "독립기관 시범", NotificationType.CORE_DIRECT, "local-standalone-api-key");
            tenants.save(standalone);
            workplaces.save(new Workplace("STANDALONE", "시범 사업장", "1234567890"));
        }
    }
}
