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
GITHUB_REDIRECT_URI=http://localhost:8080/login/oauth2/code/github
JWT_SECRET=<base64-encoded-random-key>
JWT_ISSUER=skillherd
JWT_ACCESS_TOKEN_EXPIRATION=30m
CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:5173
```

JWT 키는 32바이트 이상의 난수를 Base64로 인코딩한 값입니다. PowerShell에서 다음 명령으로 생성할 수 있습니다.

```powershell
[Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

`local`은 JPA `update`를, `dev`는 `validate`를 기본으로 사용합니다. `dev`에서는 DB 접속 정보와 `CORS_ALLOWED_ORIGINS`를 지정하고 스키마를 먼저 준비합니다.

## 공통 구성

- API는 `Authorization: Bearer <access-token>`으로 인증합니다. 인증 세션과 로그인 폼은 사용하지 않습니다.
- Swagger UI(`/swagger-ui/index.html`), OpenAPI(`/v3/api-docs`), OPTIONS와 오류 디스패치를 허용하고 나머지 요청은 인증이 필요합니다.
- Swagger의 Authorize에는 `Bearer` 접두사 없이 토큰 값만 입력합니다.
- JWT의 subject와 인증 principal은 Skillherd 내부 회원 ID입니다. 권한은 서버에서 확인한 `ROLE_` 형식의 값으로 발급합니다.
- GitHub 회원 가입·로그인과 Access Token 발급 API는 회원 도메인 구현 시 연결합니다. 현재 설정은 해당 API를 제공하지 않습니다.
- CORS는 허용한 출처의 Authorization 헤더를 지원하며 쿠키 인증은 허용하지 않습니다.
- `BaseTimeEntity`를 상속하면 UTC 기준 `Instant` 생성·수정 시각이 기록됩니다.
- 응답은 `status`, `code`, `message`, `data` 순서이며 null 데이터는 생략합니다. `GlobalSliceResponse`는 1부터 시작하는 페이지를 반환합니다.

## 검증

```powershell
.\gradlew.bat test
```

테스트 프로필은 H2와 테스트 전용 키를 사용하므로 외부 DB·GitHub 인증 정보 없이 실행할 수 있습니다.
