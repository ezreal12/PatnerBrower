# PatnerBrower

Last updated: 2026-12-20

Android WebView에서 LLM으로 브라우저 작업을 계획·실행·검증하는 앱입니다. 자연어 지시를 입력하면 LLM이 단계별 계획을 만들고, 각 단계에 필요한 JavaScript를 생성해 WebView에서 실행한 뒤 결과를 검증합니다.

## 주요 기능 / 용도

- **WebView 브라우저**: 앱 시작 시 `https://www.google.com`을 로드하고 뒤로 가기 동작을 WebView 히스토리에 연결합니다.
- **HTML 보기**: 현재 페이지의 `document.documentElement.outerHTML`을 읽어 다이얼로그로 표시합니다.
- **지시 입력 및 자동 실행**: `지시 입력` 다이얼로그에서 작업을 입력하면 다음 순서로 진행합니다.
  1. `LlmApiService.generatePlan()`이 사용자 지시로 번호가 매겨진 단계별 계획을 생성합니다.
  2. `PlanExecutor`가 각 단계마다 현재 페이지 HTML을 정리(`<head>`, `<script>`, `<style>`, `<svg>`, 긴 `class`/`data-*` 속성 축약, 8,000자 초과 시 본문 축약)한 뒤 `generateCodeForPlan()`으로 JavaScript 코드를 생성합니다.
  3. 생성된 코드를 WebView에서 실행하고 1초 후 `verifyPlanExecution()`으로 페이지 HTML과 단계 내용을 LLM에 보내 성공 여부를 확인합니다.
  4. 검증 실패 시 피드백을 붙여 코드 생성을 다시 시도하며, 최대 재시도 횟수는 `MAX_RETRIES = 2`입니다. 재시도를 소진하거나 검증 호출이 실패하면 다음 단계로 넘어갑니다.
- **실행 상태 UI**: 진행률, 현재 단계, 완료 단계 목록을 보여주고 실행 취소 버튼을 제공합니다.

## 사용법 / 실행 방법

### 요구사항

- Android SDK 및 Android Studio(또는 Gradle 실행 환경)
- `minSdk = 29`, `targetSdk = 35`, `compileSdk = 35`
- Java 11 (`sourceCompatibility` / `targetCompatibility = JavaVersion.VERSION_11`)
- Android Gradle Plugin `8.9.1`, Gradle wrapper `8.11.1`
- 인터넷 접근 권한(`android.permission.INTERNET`)
- 환경 변수 `ARLIAI_API_KEY`에 ArliAI API 키 설정

### API 키

`SecureConfig`는 API 키를 `System.getenv("ARLIAI_API_KEY")`에서 읽고, 모델은 `Qwen2.5-32B-Instruct`로 고정되어 있습니다. API 요청은 `https://api.arliai.com/v1/chat/completions`로 전송됩니다. 현재 소스에는 앱 내부 API 키 입력 화면이나 키 저장 UI가 없습니다.

### 빌드 및 실행

Gradle wrapper(`gradlew`, `gradlew.bat`)가 포함되어 있습니다. Android Studio에서 프로젝트를 열거나 Gradle wrapper로 빌드한 뒤 기기에 설치해 실행합니다. 앱을 실행하면 WebView가 열리고 하단의 `HTML 보기`, `지시 입력` 버튼을 사용할 수 있습니다.

작업을 실행하려면:

1. WebView에서 대상 페이지로 이동합니다.
2. `지시 입력`을 누르고 수행할 작업을 입력한 뒤 `전송`을 누릅니다.
3. 실행 상태 다이얼로그에서 단계별 진행 상황을 확인합니다. 필요하면 `취소`로 실행을 중단합니다.

## 저장소 구조

```text
PatnerBrower/
├─ app/
│  ├─ build.gradle.kts                  # 앱 모듈 설정 (SDK, 의존성)
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml         # INTERNET 권한, MainActivity 선언
│     │  ├─ java/com/ezreal12/patnerbrower/
│     │  │  ├─ MainActivity.java         # WebView, UI, 다이얼로그, 버튼 처리
│     │  │  ├─ api/LlmApiService.java    # ArliAI API 호출 (계획/코드/검증)
│     │  │  ├─ config/SecureConfig.java  # ARLIAI_API_KEY 환경 변수, 모델 상수
│     │  │  └─ execute/PlanExecutor.java # 계획 순차 실행, 재시도, HTML 정리
│     │  └─ res/                         # 레이아웃, 리소스
│     ├─ doc/                            # LLM 통합 및 ArliAI API 참고 문서
│     ├─ test/                           # 단위 테스트 예제
│     └─ androidTest/                    # 계측 테스트 예제
├─ gradle/
│  ├─ libs.versions.toml                # 의존성/플러그인 버전 카탈로그
│  └─ wrapper/                          # Gradle wrapper 설정
├─ build.gradle.kts
├─ settings.gradle.kts
├─ gradle.properties
├─ gradlew / gradlew.bat
└─ .cursor/rules/my-cu.mdc
```

## 요구사항 / 주의사항

- API 키가 없거나 비어 있으면 LLM 호출이 `"API 키가 설정되지 않았습니다."` 오류로 실패합니다.
- HTML은 코드 생성/검증 요청에서 최대 10,000자로 잘라서 전송하며(`LlmApiService`), `PlanExecutor`가 그 전에 HTML을 정리합니다. 복잡하거나 동적인 페이지는 결과가 모델 성능에 따라 달라질 수 있습니다.
- 코드 생성과 검증 호출은 OkHttp 타임아웃이 각각 30초(`connect`/`read`/`write`)로 설정되어 있습니다.
- 앱은 현재 페이지의 HTML을 외부 LLM API(`https://api.arliai.com/v1/chat/completions`)로 전송하므로 민감한 페이지나 개인정보가 포함된 페이지에서 사용할 때 주의해야 합니다.
- `app/src/main/assets/README.md`와 `app/src/doc/llm_integration_guide.md`에는 `EncryptedSharedPreferences` 기반 API 키 저장, API 설정 화면(`ApiSettingsActivity`) 등이 언급되어 있지만 현재 소스에는 해당 구현이 없습니다. 실제 동작은 이 README와 Java 소스를 기준으로 확인해야 합니다.
- `app/src/doc/api/`에는 ArliAI API 참고 문서가 포함되어 있습니다.
