# sensitive-mask

A small Java 21 library that masks Korean resident registration numbers, card numbers, mobile numbers, account-like numbers and e-mail addresses in text, plus a Logback layout that applies it to log lines.
Detection is a single left-to-right scan with per-rule checks (date validity, Luhn), not regular expressions, so long input cannot trigger catastrophic backtracking.
It was written to practise the problem, not extracted from a production system.

AI 코딩 도구(Claude, Codex)와 함께 만들었습니다.

## 어떤 문제를 푸나

장애를 조사하려고 로그를 열어 보면 "결제 실패: 카드 4111…", "가입 오류 900101-1234567", 예외 메시지 속 전화번호처럼 개인정보가 그대로 남아 있는 일이 흔합니다.
개발자가 `log.info` 를 찍을 때마다 일일이 가리기는 어렵고, 반대로 숫자 모양만 보고 다 가리면 주문번호·금액·날짜까지 지워져 로그를 읽을 수 없습니다.

이 라이브러리는 **로그가 찍히는 마지막 단계**에서 한 번에 가리되, 개인정보가 아닌 숫자는 되도록 건드리지 않도록 규칙마다 모양과 검증을 둡니다.

## 쓰는 법

모듈 두 개입니다. 아직 Maven Central 에 올리지 않았으니 받아서 설치합니다.

```bash
git clone <이 저장소> && cd sensitive-mask && mvn -B install
```

**글자만 가리기** (`sensitive-mask-core`, 의존성 없음). 실행해 볼 수 있는 짧은 예는 `examples/MaskDemo.java`.

```java
Masker masker = Masker.defaults();
masker.mask("주민번호 900101-1234567, 카드 4111 1111 1111 1111");
// 주민번호 900101-*******, 카드 4111 **** **** 1111

Masker custom = Masker.builder()
        .keep(Masker.Kind.CARD, 6, 4)      // 규칙마다 앞·뒤로 남길 글자 수
        .disable(Masker.Kind.ACCOUNT)       // 규칙 끄기
        .maskChar('#')
        .build();
```

**Logback** (`sensitive-mask-logback`, Logback 은 `provided`). `examples/logback.xml`:

```xml
<encoder class="ch.qos.logback.core.encoder.LayoutWrappingEncoder">
  <layout class="io.github.choinchan.sensitivemask.logback.MaskingPatternLayout">
    <pattern>%d{HH:mm:ss} %-5level %logger{20} - %msg [phone=%X{userPhone}]%n%ex</pattern>
  </layout>
</encoder>
```

레이아웃이 만든 줄 전체를 가리므로 메시지, 예외 글(`Caused by` 원인 사슬 포함), 패턴에 찍은 MDC 값이 모두 대상입니다. 끌 규칙은 `<disabled>PHONE,EMAIL</disabled>`, 남길 글자 수 등은 코드에서 `setMasker(...)`.

## 동작 표

기본 남김 값은 `Masker.Builder` 에서 바꿀 수 있습니다. 숫자 규칙은 숫자만 세고 `-`·공백은 그대로 둡니다.

| 규칙 | 가리는 조건 | 기본으로 남김 | 예 |
|---|---|---|---|
| 주민등록번호 | 숫자 13자리(붙여쓰기 또는 6-7 하이픈), 7번째 숫자 1~8, **월·일이 달력에 있는 날짜**(윤년 반영). 끝자리 검증은 보지 않음 | 앞 6 | `900101-*******` |
| 카드번호 | 13~19자리, 앞자리가 카드사 범위(4, 51~55, 22~27, 34·35·37, 6, 9), **룬 검사 통과**, 4자리씩(또는 4-6-5) 공백·하이픈 | 앞 4·뒤 4 | `4111 **** **** 1111` |
| 휴대폰번호 | 010·011·016~019 로 시작하는 10·11자리(3-3-4, 3-4-4 모양 또는 붙여쓰기), `+82 10-…` 도 | 앞 3·뒤 4 (`+82`는 항상 보임) | `010-****-5678` |
| 계좌번호 | 하이픈으로 나뉜 3~4묶음, 묶음당 2~8자리, 전체 10~14자리. 날짜(`2024-12-24-…`)로 시작하면 제외 | 뒤 4 | `***-***-**6789` |
| 메일 | `아이디@도메인.최상위(영문 2자 이상)` | 아이디 앞 1 | `u***@example.com` |

가리지 않는 것(테스트로 고정): 금액 `1,234,567,890원`·`1234567890123.45`, 날짜·시각, 주문번호 `ORD-20241224-0001`, 버전 `3.11.2`, IP, epoch 밀리초, UUID, 룬 검사 실패 번호, 월·일이 틀린 주민번호 모양, 영문자·숫자에 바로 붙은 숫자(`ab4111…`), 줄바꿈 때문에 갈라진 숫자.
한글 조사가 바로 붙은 경우(`번호는01012345678입니다`)는 가립니다.

## 이렇게 정한 이유

- **정규식 한 줄씩(`\d{6}-\d{7}` 등)**: 짧고 읽기 쉽지만 "숫자 13개면 가림"이라 날짜가 틀린 번호·주문번호까지 건드리고, 하이픈·공백이 섞인 변형을 늘릴수록 되짚기 비용이 커집니다. 여기서는 숫자 묶음을 한 번 훑어 모아 놓고 규칙별로 모양과 검증을 합니다.
- **끝자리 검증으로 주민등록번호 판별**: 2020년 10월 이후 부여되는 번호는 끝자리가 예전 계산식과 맞지 않을 수 있어 정상 번호를 놓칠 수 있습니다. 그래서 날짜 모양과 성별 숫자만 봅니다. 대신 날짜가 맞는 13자리 주문번호는 가려질 수 있습니다.
- **Logback 메시지·예외·MDC 를 각각 변환기로 가리기**: 위치마다 설정이 늘고 하나만 빠져도 샙니다. 최종 문자열 한 곳에서 가리는 쪽을 택했고, 대신 JSON 인코더처럼 필드를 따로 내보내는 방식에는 그대로 쓸 수 없습니다.

## 못 하는 것, 약한 곳

- 휴리스틱입니다. 놓치는 것도(계좌번호가 하이픈 없이 붙어 있으면 못 알아봄, 유선 전화·해외 번호 대부분, 이름·주소) 틀리게 가리는 것도 있습니다(날짜 모양이 맞는 13자리 주문번호, 룬 검사를 우연히 통과하는 카드 모양 번호). 법적 보장이 아니라 사고 줄이기 도구입니다.
- 카드 규칙의 앞자리 범위는 흔한 카드사 기준으로 제가 정한 근사입니다(국내 전용 카드 등 빠진 범위가 있을 수 있음).
- Logback 레이아웃은 텍스트 줄 전체를 가립니다. JSON 로그, 별도 appender 로 나가는 구조화 필드, Logback 이 아닌 로깅은 대상이 아닙니다.
- 계좌 규칙은 은행별 실제 자릿수 표가 아니라 모양(하이픈 3~4묶음)만 봅니다.
- 되짚기가 없다는 것은 정규식을 쓰지 않은 구조와 긴 입력 테스트로 보인 것이지 수학적 증명을 붙인 것은 아닙니다.

## 테스트

`mvn -B verify` (Java 21). 총 68개 (core 62, logback 6).

- 가려야 할 것 24개·가리면 안 되는 것 18개를 표로 고정(하이픈 있음/없음, 한 줄에 여러 개, 줄바꿈, 한글 조사 붙음 포함), 남김 글자 수·규칙 끄기·가림 문자 설정.
- 긴 글: 2MB 안팎의 "정규식이 괴로워할" 모양 13가지(`1-` 반복, 한 덩어리 숫자 200만 개, `@` 200만 개, 아주 긴 메일 아이디·도메인 등)가 5초 제한 안에 끝나는지, 실제 모양의 로그 2만 줄에서 비밀 값이 전부 가려지는지(기대 문자열 전체 비교).
- Logback: 메시지 인자, MDC 값, 예외 메시지와 3단계 원인 사슬, 일반 숫자 보존, 사용자 지정 규칙.
