# Spring MVC용 API Rate Limiter

![Java 21](https://img.shields.io/badge/Java%2021-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 4.0.1](https://img.shields.io/badge/Spring%20Boot%204.0.1-528321?style=flat-square&logo=springboot&logoColor=white)
![Spring MVC](https://img.shields.io/badge/Spring%20MVC-327446?style=flat-square&logo=spring&logoColor=white)
![Jakarta Servlet](https://img.shields.io/badge/Jakarta%20Servlet-285B75?style=flat-square)
![Lombok](https://img.shields.io/badge/Lombok-A33434?style=flat-square)

![JUnit](https://img.shields.io/badge/JUnit-24784A?style=flat-square&logo=junit5&logoColor=white)
![AssertJ](https://img.shields.io/badge/AssertJ-1C577A?style=flat-square)
![Gradle](https://img.shields.io/badge/Gradle-02303A?style=flat-square&logo=gradle&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)
![GitHub Packages](https://img.shields.io/badge/GitHub%20Packages-24292F?style=flat-square&logo=github&logoColor=white)

Spring MVC에서 API 경로별 요청 횟수를 제한하는 라이브러리

[요청 처리](#filter) · [집계 기준](#factor) · [동작 예시](#분당-2회-제한-예시) · [설치](#설치) · [설정](#설정) · [프록시 환경](#프록시-환경-설정) · [Spring WebFlux 버전](https://github.com/dev-yunseong/api-limit-webflux)

<a id="filter"></a>

## 제한 정책과 요청 처리

![필터가 경로별 규칙을 선택하고 Factor로 키를 추출한 뒤 교체 가능한 RateLimitStorage에서 한도를 검사하는 과정](docs/request-flow.svg)

- **정책 설정** — [Spring Boot 자동 설정](src/main/java/dev/yunseong/apilimitmvc/config/ApiLimitAutoConfiguration.java)에서 YAML 규칙과 서비스의 `LimitRule` 빈을 함께 등록
- **요청 처리** — [필터](src/main/java/dev/yunseong/apilimitmvc/filter/ApiLimitFilter.java)에서 경로별 규칙 검사. 하나라도 한도를 초과하면 HTTP 429 반환
- **사용자 식별** — `Factor`로 요청에서 집계 키 추출. 경로별 허용 횟수와 기간은 그대로 두고 식별 방식만 교체

<a id="factor"></a>

## 집계 기준

| YAML `factor` | 기본 구현체 | 집계 키 |
| --- | --- | --- |
| `IP` | [`IPFactor`](src/main/java/dev/yunseong/apilimitmvc/domain/IPFactor.java) | 클라이언트 IP 주소 |
| `COOKIE` | [`CookieFactor`](src/main/java/dev/yunseong/apilimitmvc/domain/CookieFactor.java) | `api_limit` 쿠키 값 |

- **쿠키 발급** — `COOKIE` 설정에서 `api_limit` 쿠키가 없으면 유효 기간 1일의 쿠키 발급

### 예시) 사용자 ID로 요청 제한하기

- **인증 필터** — 미인증 요청은 차단하고 로그인한 사용자의 ID를 요청 속성 `userId`에 `Long`으로 저장

```java
@Bean
LimitRule<Long> reportLimit() {
    Factor<Long> userId = (request, response) ->
        Objects.requireNonNull((Long) request.getAttribute("userId"));
    return new LimitRule<>("/reports/**", 2, Duration.ofMinutes(1), userId);
}
```

- **[`Factor`](src/main/java/dev/yunseong/apilimitmvc/domain/Factor.java)** — 같은 IP에서도 `userId`별로 `/reports/**` 한도 적용

### 저장소 교체

- **기본 구성** — [인메모리 저장소](src/main/java/dev/yunseong/apilimitmvc/storage/InMemoryRateLimitStorage.java)에서 서버 인스턴스별로 한도 관리
- **여러 서버 간 공유** — Redis 등 외부 저장소에 연결하는 [`RateLimitStorage<Object>`](src/main/java/dev/yunseong/apilimitmvc/storage/RateLimitStorage.java) 구현체를 빈으로 등록

## 분당 2회 제한 예시

| 요청 시각 | 0초 | 50초 | 55초 | 61초 | 62초 |
| --- | --- | --- | --- | --- | --- |
| 처리 결과 | 허용 | 허용 | 429 | 허용 | **429** |

- **슬라이딩 윈도우** — 직전 1분간 허용된 요청만 집계. 62초에는 50초와 61초 요청이 남아 한도 도달
- **동시 요청** — 기본 저장소는 집계 키와 기간을 묶고 `compute` 안에서 만료 기록 삭제, 한도 확인, 허용 시각 기록을 한 번에 처리

[저장소 구현](https://github.com/dev-yunseong/api-limit-mvc/blob/87a8b11c419e1d62d23995e4f5e2132e7a0c9630/src/main/java/dev/yunseong/apilimitmvc/storage/InMemoryRateLimitStorage.java#L31-L44) · [집계 테스트](src/test/java/dev/yunseong/apilimitmvc/storage/InMemoryRateLimitStorageTest.java) · [저장소 교체 테스트](src/test/java/dev/yunseong/apilimitmvc/config/ApiLimitAutoConfigurationTest.java) · [필터 테스트](src/test/java/dev/yunseong/apilimitmvc/filter/ApiLimitFilterTest.java)

## 시작하기

### 설치

- **의존성 설정** — [GitHub Packages](https://github.com/dev-yunseong/api-limit-mvc/packages)의 [Maven 저장소](gradle/publish.gradle) 설정 후 [build.gradle](build.gradle)에 추가

```groovy
dependencies {
    implementation 'dev.yunseong:api-limit-mvc:0.2.0'
}
```

### 설정

`application.yml`

```yaml
api-limit:
  rules:
    - path: /api/**
      limit: 100
      duration: 1m
      factor: IP
```

### 프록시 환경 설정

- **IP 전달** — `client-ip-header`에 실제 사용자 IP를 전달하는 헤더 이름 지정
- **헤더 위조 방지** — 원본 서버 직접 접근 차단. 프록시가 외부 요청의 헤더를 실제 접속 IP로 덮어쓰도록 설정

```yaml
api-limit:
  client-ip-header: CF-Connecting-IP   # nginx 설정에 따라 X-Real-IP 등으로 변경
  rules:
    - path: /api/**
      limit: 100
      duration: 1m
      factor: IP
```

- **주소 선택** — 헤더가 단일 IP 주소일 때만 사용. 값이 없거나 유효하지 않으면 연결 상대의 주소 사용

<details>
<summary>이용자 IP 판별 방식 변경</summary>

- **주소 추출 방식 변경** — `ClientIpResolver` 빈으로 기본 구현 교체

```java
@Bean
ClientIpResolver clientIpResolver() {
    return request -> /* 이용자 IP 주소를 반환하는 식 */;
}
```

</details>
