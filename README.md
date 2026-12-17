# Spring MVC용 API Rate Limiter

![Java 21](https://img.shields.io/badge/Java%2021-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 4.0.1](https://img.shields.io/badge/Spring%20Boot%204.0.1-528321?style=flat-square&logo=springboot&logoColor=white)
![Spring MVC](https://img.shields.io/badge/Spring%20MVC-327446?style=flat-square&logo=spring&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-02303A?style=flat-square&logo=gradle&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)

## 📋 프로젝트 개요

API 경로별로 이용자의 요청 횟수를 제한하는 Spring Boot 라이브러리입니다. Java 서블릿 필터가 요청을 검사하므로 각 컨트롤러에 제한 로직을 따로 작성할 필요가 없습니다.

### 🎯 핵심 특징

- **경로별 한도** — API 경로 패턴마다 허용 횟수와 집계 기간을 지정합니다.
- **이용자 식별** — IP 주소나 쿠키를 사용하거나 서비스에서 식별 키를 직접 정의합니다.
- **슬라이딩 윈도우** — 새 요청이 들어올 때마다 직전 집계 기간의 허용 기록을 확인합니다.

[배포 구조](#deployment) · [설계](#요청-제한-규칙과-이용자-식별) · [동작 예시](#분당-2회-제한-예시) · [설치](#설치) · [설정](#설정) · [프록시 환경](#프록시-환경-설정) · [Spring WebFlux 버전](https://github.com/dev-yunseong/api-limit-webflux)

## 🛠 기술 스택

[Gradle 빌드 설정](build.gradle)은 JDK 21과 Spring Boot 4.0.1을 사용합니다. Java 서블릿의 `Filter`가 요청을 검사하고 허용된 요청을 `FilterChain`에 넘깁니다.

## 🏗 시스템 아키텍처

```mermaid
flowchart LR
    A[요청] --> B{경로에 규칙이 있는가?}
    B -->|없음| F[다음 필터]
    B -->|있음| C[Factor로 키 생성]
    C --> D{모든 규칙을 통과했는가?}
    D -->|예| F
    D -->|아니요| E[HTTP 429]
```

<a id="deployment"></a>

## 📦 배포 아키텍처

이 라이브러리는 Maven 패키지로 배포합니다. 사용하는 서비스가 Gradle 의존성으로 추가하면 해당 애플리케이션 안에서 Servlet Filter가 요청을 검사합니다.

```mermaid
flowchart TB
    A["main 푸시"] --> B["GitHub Actions · JDK 21"]
    B -->|Gradle publish| C["GitHub Packages · api-limit-mvc"]
    C -->|의존성 다운로드| D["서비스 빌드"]
    D --> E["Spring Boot 애플리케이션"]
    E --> F["Servlet Filter"]
```

[배포 워크플로](.github/workflows/publish.yml)는 `main`에 푸시하면 `./gradlew publish`를 실행합니다. [게시 설정](gradle/publish.gradle)에서 패키지 이름과 Maven 저장소 주소를 확인할 수 있습니다.

**운영 시 주의 사항** — 서비스를 여러 인스턴스로 실행하면 각 인스턴스의 메모리에 요청 시각 목록이 따로 생깁니다. 한 이용자의 요청이 여러 인스턴스로 분산되면 서비스 전체의 허용 횟수는 인스턴스 한 곳의 설정값을 넘을 수 있습니다.

## 📁 프로젝트 구조

### 요청 제한 규칙과 이용자 식별

서비스마다 이용자를 구분하는 방법이 다릅니다. **식별 키를 만드는 코드와 한도를 검사하는 필터를 분리**해 서비스가 식별 방식을 바꿔도 같은 필터를 쓸 수 있습니다.

| 구성 요소 | 역할 |
| --- | --- |
| [Spring Boot 자동 설정](src/main/java/dev/yunseong/apilimitmvc/config/ApiLimitAutoConfiguration.java) | YAML 규칙과 서비스가 등록한 `LimitRule` 빈을 모아 필터에 전달합니다. |
| [`Factor`](src/main/java/dev/yunseong/apilimitmvc/domain/Factor.java) | IP 주소나 쿠키로 이용자를 구분합니다. 서비스 고유의 키가 필요하면 이 인터페이스를 구현합니다. |
| [인메모리 저장소](src/main/java/dev/yunseong/apilimitmvc/storage/InMemoryRateLimitStorage.java) | 키별로 요청을 허용한 시각을 기록하고 집계 기간이 지난 기록을 제외합니다. |
| [요청 필터](src/main/java/dev/yunseong/apilimitmvc/filter/ApiLimitFilter.java) | 요청 경로에 해당하는 규칙을 모두 검사하고 한도 초과 시 `429 Too Many Requests`를 반환합니다. |

기본 저장소는 **서버 인스턴스별로** 집계합니다. 같은 인스턴스에서 여러 규칙이 동일한 키를 반환하면 요청 기록을 공유합니다.

## 🔧 요청 집계 방식

### 허용한 요청 시각을 저장하는 이유

시간이 지날 때마다 오래된 요청만 집계에서 빠져야 합니다. 키별로 허용한 시각을 보관하고 새 요청이 오면 집계 기간보다 오래된 기록을 제거합니다. 차단한 요청은 목록에 넣지 않습니다.

```java
timestamps.removeIf(timestamp -> now - timestamp > duration.toMillis());

if (timestamps.size() < limit) {
    timestamps.add(now);
    return true;
}

return false;
```

[슬라이딩 윈도우 검사 · InMemoryRateLimitStorage.java L20–27](https://github.com/dev-yunseong/api-limit-mvc/blob/ef4a1cd4d09d3ce7871f90d6ef786581d1af60c8/src/main/java/dev/yunseong/apilimitmvc/storage/InMemoryRateLimitStorage.java#L20-L27)

**경계 조건** — 비교 연산자가 `>`이므로 정확히 60초가 지난 기록도 1분 제한에 포함됩니다. 메서드 전체가 `synchronized`이므로 같은 저장소를 사용하는 서로 다른 키의 요청도 이 검사 구간을 순서대로 통과합니다.

### 분당 2회 제한 예시

한 이용자가 같은 API에 다섯 번 요청했다고 가정합니다. MVC는 요청 시각을 기준으로 직전 1분 동안 허용한 요청을 셉니다.

| 경과 시간 | 0초 | 50초 | 55초 | 61초 | 62초 |
| --- | --- | --- | --- | --- | --- |
| 필터 판단 | 허용 | 허용 | **429** | 허용 | **429** |

61초에는 0초에 보낸 요청만 집계에서 빠집니다. 50초와 61초에 이미 두 번 허용했으므로 **62초의 요청은 차단합니다.**

## ✅ 테스트 전략

[필터 테스트](src/test/java/dev/yunseong/apilimitmvc/filter/ApiLimitFilterTest.java)에서는 한도를 넘긴 요청이 다음 필터로 전달되지 않는지, 규칙에 없는 경로는 집계에서 빠지는지 확인합니다. 같은 프록시를 거친 두 이용자의 요청도 보내 헤더 설정에 따라 한도가 분리되는지 비교합니다.

## 🚀 시작하기

### 설치

`build.gradle`에 의존성을 추가합니다.

```groovy
dependencies {
    implementation 'dev.yunseong:api-limit-mvc:0.1.1'
}
```

### 설정

`application.yml` 또는 `application.properties`에 요청 제한 규칙을 지정합니다.

- `api-limit.rules`에 아래 항목으로 구성한 규칙을 나열합니다.
  - `path`는 규칙을 적용할 요청 경로 패턴입니다.
  - `limit`은 집계 기간에 허용할 최대 요청 횟수입니다.
  - `duration`은 요청을 집계할 기간입니다. `1s`, `1m`, `1h`처럼 지정합니다.
  - `factor`는 이용자를 구분하는 방식입니다. YAML에서는 `IP`와 `COOKIE`를 지원합니다.
- `api-limit.client-ip-header`는 `factor: IP`로 집계할 때 이용자 주소를 읽을 헤더 이름입니다. 기본값은 비어 있습니다. [프록시 환경 설정](#프록시-환경-설정)을 참고하세요.

#### IP 주소별 분당 100회 제한

`application.yml`에 다음과 같이 설정하면 같은 IP 주소에서 `/api/` 아래의 모든 경로로 보낸 요청을 합산합니다. 한도를 넘으면 서버가 `429 Too Many Requests`로 응답합니다.

```yaml
api-limit:
  rules:
    - path: /api/**
      limit: 100
      duration: 1m
      factor: IP
```

## 💡 프록시 뒤에서 이용자별 한도 유지하기

### 프록시 환경 설정

`factor: IP`는 기본적으로 애플리케이션에 연결한 상대의 주소를 사용합니다. 프록시가 있으면 여러 이용자의 요청이 프록시 IP 하나로 집계되어 **모든 이용자가 한도를 공유할 수 있습니다.**

`server.forward-headers-strategy` 설정과 서버가 신뢰하는 프록시 범위를 확인하세요. 예를 들어 Tomcat의 `RemoteIpValve`가 사설 주소만 내부 프록시로 취급하면 Cloudflare처럼 공인 IP 주소를 사용하는 CDN은 이 범위에 포함되지 않습니다.

> **헤더를 지정하기 전에 프록시를 우회하는 요청을 차단하세요.** 원본 서버가 프록시 주소 대역에서만 요청을 받도록 제한하거나 터널을 사용하세요. 프록시가 클라이언트가 보낸 헤더를 실제 이용자 주소로 덮어쓰는지도 확인해야 합니다. 원본 서버에 직접 접근할 수 있으면 호출자가 헤더 값을 바꿔 제한을 피할 수 있습니다.

프록시가 이용자 주소를 헤더로 전달한다면 아래와 같이 헤더 이름을 지정합니다.

```yaml
api-limit:
  client-ip-header: CF-Connecting-IP   # nginx 설정에 따라 X-Real-IP 등으로 변경
  rules:
    - path: /api/**
      limit: 100
      duration: 1m
      factor: IP
```

지정한 헤더에 IP 주소가 하나만 있을 때 해당 주소를 사용합니다. 헤더가 없거나 값이 호스트 이름 또는 쉼표로 구분한 주소 목록이면 연결 상대의 주소를 사용합니다.

서비스에서 직접 주소를 판별하려면 `ClientIpResolver` 빈을 등록하세요. 자동 설정은 이 빈이 있으면 기본 구현을 등록하지 않습니다.

```java
@Bean
ClientIpResolver clientIpResolver() {
    return request -> /* 이용자 IP 주소를 반환하는 식 */;
}
```
