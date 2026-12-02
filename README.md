# contract-core

온프레미스 전자근로계약 코어 솔루션 (`https://github.com/dibsme/contract-core.git`).

고용주가 계약서 작성과 본인 서명을 원스톱으로 완료한 뒤 발송하면, 근로자가 서명 화면에서 주소를 직접 입력하고 최종 서명(또는 거절)함으로써 계약이 즉시 완결되는 전자계약 엔진입니다.

## 주요 기능
- **연계형 API (`/api/v1/**`)**: `X-Api-Key` 테넌트 인증, `Idempotency-Key` 멱등 발송, 고용주 선서명 데이터(`signatureData`) 수납, 주소 AES-256-GCM 암호화 역추출, `Outbox` HMAC-SHA256(`X-Core-Signature`) 웹훅 통보, 완료본 PDF/감사추적인증서 보관 및 수령 확인
- **독립형 내장 웹 (`/portal/**`)**: Thymeleaf 기반 사업장 계약 작성·즉시 서명·연소자 첨부·발송·거절 복제 재작성, 근로자 초대 토큰(SHA-256 해시)·OTP 본인확인·서명 진입(새 창 기본, `iframe_allowed` 선택)·PDF 수령 확인

## 로컬 실행 (Java 17)
```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-17.jdk/Contents/Home
export CONTRACT_CRYPTO_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
export MODUSIGN_WEBHOOK_TOKEN=dev-modusign-token
./gradlew test
./gradlew bootRun --args='--spring.profiles.active=local'
```

## 실모두싸인(`http`) 전환 체크리스트
1. `contract.modusign.mode=http` 설정 및 `HttpModusignClient` 빈 등록
2. `ModusignRequestMapper`의 필드명/참여자 구조를 모두싸인 온프레미스 설치본 버전 스펙과 최종 대조
3. `application-prod.yml`(외부 설정)에 PostgreSQL 15+, `CONTRACT_CRYPTO_KEY`, `MODUSIGN_WEBHOOK_TOKEN`, 운영 `storage.dir` 주입
