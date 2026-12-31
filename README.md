# Skillherd Backend

Java 21 / Spring Boot 4.2 기반 백엔드입니다.

## 실행 설정

IDE 실행 구성이나 서버 환경변수에 값을 등록합니다. Spring Boot는 `.env` 파일을 자동으로 읽지 않습니다.

```dotenv
SPRING_PROFILES_ACTIVE=local
DB_URL=jdbc:postgresql://localhost:5432/skillherd_local
DB_USERNAME=skillherd_local
DB_PASSWORD=<database-password>
GITHUB_CLIENT_ID=<github-app-client-id>
GITHUB_CLIENT_SECRET=<github-app-client-secret>
GITHUB_REDIRECT_URI=http://localhost:8080/api/v1/auth/github/callback
GITHUB_LOGIN_SUCCESS_URI=http://localhost:5173/
GITHUB_LOGIN_ATTEMPT_TTL=10m
JWT_SECRET=<base64-encoded-random-key>
JWT_ISSUER=skillherd
JWT_ACCESS_TOKEN_EXPIRATION=30m
CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:5173
```

JWT 키는 32바이트 이상의 난수를 Base64로 인코딩한 값입니다. PowerShell에서 다음 명령으로 생성할 수 있습니다.

```powershell
[Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

`local`은 JPA `update`를, `dev`는 `validate`를 기본으로 사용합니다. `dev`에서는 DB 접속 정보와 `CORS_ALLOWED_ORIGINS`를 지정하고, 시작 전에 아직 적용하지 않은 DDL을 [회원](db/migrations/001_create_members.sql), [Ranch·멤버십](db/migrations/002_create_ranches_and_member_ranches.sql), [Ranch 초대](db/migrations/003_create_ranch_invitations.sql), [Ranch 초대 상태 변경](db/migrations/004_update_ranch_invitations.sql), [Ranch 초대 거절 상태 추가](db/migrations/005_add_ranch_invitation_refusal.sql) 순서로 적용합니다. 기존 `local` DB에 `token_hash`가 있다면 백엔드 시작 전에 `004`를 적용합니다.

## Docker Desktop으로 로컬 실행

Docker Desktop을 시작하고 위 실행 설정을 참고해 프로젝트 루트에 `.env.docker`를 만듭니다. `DB_PASSWORD`, `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET`, `JWT_SECRET`을 각각 `KEY=value` 형식으로 지정합니다.

다음 명령은 Spring Boot 이미지를 빌드하고 PostgreSQL과 백엔드가 준비될 때까지 기다립니다.

```powershell
.\docker-up.bat
```

기본 API 주소는 `http://localhost:8080`입니다. `SERVER_PORT`를 바꾸면 `GITHUB_REDIRECT_URI`와 GitHub App에 등록한 콜백 주소의 포트도 맞춥니다. 백엔드는 `local` 프로필의 JPA 설정으로 Compose 내부 PostgreSQL에 스키마를 생성합니다.

```powershell
docker compose --env-file .env.docker logs -f backend
docker compose --env-file .env.docker down
```

`docker compose down`으로 컨테이너를 종료한 뒤에도 PostgreSQL 데이터는 Compose 볼륨에 남습니다.

## GitHub OAuth

1. GitHub App의 Callback URL에 `GITHUB_REDIRECT_URI`와 같은 주소를 등록합니다. `dev`는 HTTPS 콜백과 프론트엔드 완료 주소를 환경변수에 지정합니다.
2. 브라우저에서 `GET /api/v1/auth/github`로 이동하면 GitHub 승인 화면으로 이동합니다. 백엔드는 일회용 로그인 시도를 세션에 기본 10분간 보관합니다.
3. GitHub 승인 후 `GET /api/v1/auth/github/callback`이 GitHub 계정을 확인하고 회원을 생성하거나 갱신합니다. 회원 저장이 완료되면 `GITHUB_LOGIN_SUCCESS_URI`로 이동합니다.

콜백의 `302`는 GitHub 계정 연결 완료를 뜻합니다. 보호 API에 사용할 Skillherd JWT의 전달 계약은 별도로 정합니다. 현재 임시 세션 저장은 단일 백엔드 인스턴스를 기준으로 합니다.

## 연결 가능한 GitHub 저장소 조회

`GET /api/v1/github/repositories`는 Skillherd JWT로 회원을 확인합니다. 서버는 GitHub App 설치 토큰으로 앱에 허용된 저장소 중 해당 회원의 접근 권한이 있는 저장소를 반환합니다.

- `GITHUB_CLIENT_ID`에는 GitHub App의 Client ID를, `GITHUB_APP_PRIVATE_KEY`에는 개인키 PEM 전체 값을 지정합니다.
- `.env`에서 PEM을 여러 줄로 작성할 때는 값 전체를 작은따옴표로 감쌉니다. 한 줄로 전달할 때는 줄바꿈을 `\n`으로 표기할 수 있습니다.
- GitHub App을 대상 개인 계정이나 조직에 설치하고 조회할 저장소에 Metadata 읽기 권한을 부여합니다.

Docker Desktop에서는 `.env.docker` 또는 Compose를 실행하는 환경에 같은 변수를 지정합니다.

## 공통 구성

- API는 `Authorization: Bearer <access-token>`으로 인증합니다. 인증 세션과 로그인 폼은 사용하지 않습니다.
- Swagger UI(`/swagger-ui/index.html`), OpenAPI(`/v3/api-docs`), GitHub OAuth GET 경로, OPTIONS와 오류 디스패치를 허용합니다. 보호 API 요청에는 JWT가 필요합니다.
- Swagger의 Authorize에는 `Bearer` 접두사 없이 토큰 값만 입력합니다.
- JWT의 subject와 인증 principal은 Skillherd 내부 회원 ID입니다. 권한은 서버에서 확인한 `ROLE_` 형식의 값으로 발급합니다.
- CORS는 허용한 출처의 Authorization 헤더를 지원하며 쿠키 인증은 허용하지 않습니다.
- `BaseTimeEntity`를 상속하면 UTC 기준 `Instant` 생성·수정 시각이 기록됩니다.
- 응답은 `status`, `code`, `message`, `data` 순서이며 null 데이터는 생략합니다. `GlobalSliceResponse`는 1부터 시작하는 페이지를 반환합니다.

## 검증

```powershell
.\gradlew.bat test
```

테스트 프로필은 H2와 테스트 전용 키를 사용하므로 외부 DB·GitHub 인증 정보 없이 실행할 수 있습니다.
GitHub Actions는 PR을 열거나 변경할 때 Java 21에서 같은 Gradle 테스트를 자동으로 실행합니다.
