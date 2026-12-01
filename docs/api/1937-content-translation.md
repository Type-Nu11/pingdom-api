# 게시글·댓글·장소 텍스트 자동 번역 (#1937)

피드 카드·지도 바텀 시트에 함께 표시되는 사용자 작성 텍스트를 한 요청으로 번역합니다.
#248은 코드 변경 없이 닫혀 재사용할 기존 번역 구현·응답 형식이 없었으므로 이 문서가 최초 계약입니다.

## 확정 계약

- `POST /translations`, Bearer JWT 필수. Swagger `app` 그룹의 `콘텐츠 번역` 태그.
- 번역 공급자: 기본 Anthropic Messages API `claude-haiku-5-5`(공식 Java SDK, `TRANSLATION_PROVIDER=anthropic`). #1945에서 Qwen 계정이 모든 모델에 `AccessDenied.Unpurchased`(403)를 반환해 전환했습니다.
  thinking은 끄고 effort `low`로 호출하며, `end_turn`이 아닌 응답(`max_tokens`, `refusal`)은 저장하지 않고 `FAILED`입니다.
  `TRANSLATION_PROVIDER=bedrock`이면 Amazon Bedrock Nova Micro, `gemini`면 Gemini, `qwen`이면 Qwen-MT를 사용합니다.
- 공급자를 바꿔도 앱 API와 언어별 저장 번역(`content_translation`)은 그대로입니다. 저장 키는 콘텐츠·필드·원문 해시·언어이며 공급자를 포함하지 않으므로, 이미 저장된 번역은 계속 재사용됩니다.
- 버튼·고정 카테고리·상태·단위·리뷰 추천 태그 같은 고정 코드는 앱 i18n 범위이며 이 API로 번역하지 않습니다.

### 요청

```json
{
  "targetLanguage": "en",
  "items": [
    { "contentType": "POST", "contentId": 101, "field": "TITLE" },
    { "contentType": "POST", "contentId": 101, "field": "CONTENT" },
    { "contentType": "COMMENT", "contentId": 5501, "field": "CONTENT" },
    { "contentType": "PLACE", "contentId": 17, "field": "NAME" },
    { "contentType": "PLACE", "contentId": 17, "field": "TOURIST_SUMMARY" }
  ]
}
```

| 필드 | 규칙 |
| --- | --- |
| `targetLanguage` | 필수. 아래 지원 언어 코드. 대소문자·`_`/`-` 차이는 허용(`ZH_tw` → `zh-TW`) |
| `items` | 1~30개. 같은 항목을 중복해도 공급자는 한 번만 호출하고 응답은 요청 순서·개수 그대로 |
| `contentType` / `field` | `POST`: `TITLE`, `CONTENT` · `COMMENT`: `CONTENT` · `PLACE`: `NAME`, `ADDRESS`, `ROAD_ADDRESS`, `JIBUN_ADDRESS`, `DESCRIPTION`, `TOURIST_SUMMARY` · `PLACE_REVIEW`: `CONTENT` (#1945) |
| `contentId` | 양수 |

### 지원 언어 코드

| 코드 | 언어 | 코드 | 언어 |
| --- | --- | --- | --- |
| `ko` | 한국어 | `vi` | 베트남어 |
| `en` | 영어 | `id` | 인도네시아어 |
| `ja` | 일본어 | `es` | 스페인어 |
| `zh-CN` | 중국어(간체) | `fr` | 프랑스어 |
| `zh-TW` | 중국어(번체) | `de` | 독일어 |
| `th` | 태국어 | `ru` | 러시아어 |

사용자 프로필의 `language`는 자유 입력(최대 20자)이므로 앱이 위 코드로 변환해 보냅니다.

### 응답 (200)

```json
{
  "targetLanguage": "en",
  "items": [
    { "contentType": "POST", "contentId": 101, "field": "TITLE", "status": "TRANSLATED", "text": "Rooftop cafe in Seongsu" },
    { "contentType": "POST", "contentId": 101, "field": "CONTENT", "status": "FAILED", "text": "성수동 루프탑 카페 전망이 좋아요" },
    { "contentType": "COMMENT", "contentId": 5501, "field": "CONTENT", "status": "NOT_FOUND", "text": null },
    { "contentType": "PLACE", "contentId": 17, "field": "NAME", "status": "LOCALIZED", "text": "Gyeongbokgung Palace" },
    { "contentType": "PLACE", "contentId": 17, "field": "TOURIST_SUMMARY", "status": "ORIGINAL", "text": null }
  ]
}
```

| `status` | 의미 | `text` | 앱 처리 |
| --- | --- | --- | --- |
| `TRANSLATED` | 공급자 번역 또는 저장된 번역 | 번역문 | 번역문 표시 |
| `ORIGINAL` | 원문과 대상 언어가 같거나 원문이 비어 있음 | 원문(비어 있으면 null) | 원문 표시 |
| `LOCALIZED` | 기존 현지화 표기 사용(현재 `en` 요청의 장소 영문명) | 현지화 표기 | 표시 |
| `NOT_FOUND` | 없거나 요청자가 조회할 수 없는 콘텐츠 | null | 번역 미표시 |
| `FAILED` | 공급자 오류·시간 초과·대기열 초과·키 미설정 | 원문 | 원문 표시, 이후 재요청 가능 |

일부 항목이 실패해도 HTTP 200이며 항목별 `status`로 구분합니다.

### 오류

| HTTP | 코드 | 조건 |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | `items` 비어 있음·30개 초과, `targetLanguage` 누락, null·0 이하 ID (필드별 `errors` 포함) |
| 400 | `INVALID_REQUEST_BODY` | JSON 형식 오류, 알 수 없는 `contentType`·`field` 값 |
| 400 | `UNSUPPORTED_TRANSLATION_LANGUAGE` | 지원하지 않는 `targetLanguage` |
| 400 | `INVALID_TRANSLATION_FIELD` | 콘텐츠 종류에 없는 필드(예: `COMMENT`/`TITLE`) |
| 401 | `INVALID_TOKEN` / `EXPIRED_TOKEN` | 기존 보안 필터 계약 |

## 조회 권한

기존 조회 API에서 볼 수 있는 원문만 번역합니다. 조건을 만족하지 않으면 `NOT_FOUND`입니다.

- 게시글: 삭제되지 않았고 공개 상태이거나 요청자 본인 글(본인 글 목록처럼 숨김 글 포함).
- 댓글: 숨김되지 않았고 공개 게시글에 속하며, 답글이면 부모 댓글도 숨김되지 않음.
- 장소: 탐색 노출(`VISIBLE`)이며 영구 폐업이 아닌 장소(관광객 장소 카드와 같은 기준).
- 장소 리뷰(#1945): 공개(`VISIBLE`) 리뷰, 또는 요청자 본인의 숨김(`HIDDEN`) 리뷰. 삭제(`DELETED`) 리뷰는 제외합니다.
  장소 리뷰 목록·내 리뷰 목록과 같은 기준입니다. `PLACE_REVIEW`의 `contentId`는 장소 리뷰 ID이며 커뮤니티 댓글 ID와 다릅니다.

## 주소 필드 계약 (#1945)

앱은 화면에 실제로 표시한 주소 필드를 그대로 요청합니다. 장소 응답의 각 주소 값과 번역 필드는 1:1입니다.

| 장소 응답 필드 | 번역 `field` |
| --- | --- |
| `address` (대표 주소) | `ADDRESS` |
| `roadAddress` | `ROAD_ADDRESS` |
| `jibunAddress` | `JIBUN_ADDRESS` |

- 값이 비어 있는 주소 필드는 `ORIGINAL`, `text: null`입니다.
- 번지·건물 번호·우편번호 보존: 원문의 숫자 묶음(예: `273-13`의 `273`, `13`)이 번역문에 모두 그대로 있어야 합니다.
  하나라도 빠지거나 바뀌면 저장하지 않고 `FAILED`와 원문을 반환하며, 로그에 `reason=address_number_mismatch`를 남깁니다.

## 원문 우선순위와 같은 언어 처리

1. 장소 `NAME`은 `targetLanguage=en`이고 영문명(`english_name`)이 있으면 공급자 없이 `LOCALIZED`로 반환합니다.
   주소는 현재 저장된 현지화 표기가 없어 번역합니다.
2. 한글·가나·태국 문자·키릴 문자처럼 문자 체계로 언어가 확정되는 원문이 대상 언어와 같으면 공급자 없이 `ORIGINAL`입니다.
3. 라틴 문자·한자처럼 여러 언어가 공유하는 원문은 공급자를 호출하고, 결과가 원문과 같으면 `ORIGINAL`로 반환합니다.

## 저장·중복 과금 방지·원문 수정

- `content_translation`(V178)에 `(content_type, content_id, field, 원문 SHA-256, target_language)` 단위로 저장합니다.
- 원문이 수정되면 해시가 달라져 새 버전으로 번역합니다. 이전 버전 행은 재사용되지 않습니다.
- 같은 키를 여러 요청·서버가 동시에 요청하면 `INSERT ... ON CONFLICT` claim에 성공한 요청 하나만 공급자를 호출하고,
  나머지는 저장 결과를 기다립니다(기본 0.2초 간격). 요청 대기 한도(기본 12초) 안에 끝나지 않으면 `FAILED`와 원문을
  반환하고, 공급자 호출은 계속 진행해 결과를 저장하므로 다음 요청에서 재사용됩니다.
- 공급자 실패 시 claim을 즉시 해제해 다음 요청이 다시 시도합니다. 서버 중단 등으로 해제되지 못한 claim은 lease(기본 30초)
  만료 후 다른 요청이 가져가며, 만료된 이전 소유자는 결과를 덮어쓰지 못합니다.
- 서버 인스턴스당 공급자 동시 호출은 기본 8개, 대기열은 200개이며 초과 항목은 즉시 `FAILED`입니다.

## 설정

| 환경 변수 | 기본값 | 설명 |
| --- | --- | --- |
| `TRANSLATION_PROVIDER` | `anthropic` | `anthropic`, `bedrock`, `gemini`, `qwen`. 바꾼 뒤 앱 컨테이너 재생성 |
| `ANTHROPIC_API_KEY` | 없음 | 서버 시크릿. 없으면 공급자를 호출하지 않음 |
| `TRANSLATION_ANTHROPIC_ENABLED` | `true` | Anthropic 번역 kill switch |
| `TRANSLATION_ANTHROPIC_MODEL` | `claude-haiku-5-5` | |
| `TRANSLATION_ANTHROPIC_TIMEOUT` / `TRANSLATION_ANTHROPIC_MAX_RETRIES` | `PT10S` / `1` | SDK 요청 timeout·재시도(429·5xx·연결 오류) |
| `TRANSLATION_ANTHROPIC_MAX_TOKENS` | `4096` | |
| `TRANSLATION_BEDROCK_ENABLED` | `true` | Bedrock 번역 kill switch |
| `TRANSLATION_BEDROCK_REGION` / `TRANSLATION_BEDROCK_MODEL_ID` | `us-east-1` / `amazon.nova-micro-v1:0` | |
| `TRANSLATION_BEDROCK_CREDENTIALS_PROVIDER` | `instance-profile` | `instance-profile`은 EC2 역할만 사용. `default`는 AWS 기본 provider chain(로컬) |
| `TRANSLATION_BEDROCK_API_CALL_TIMEOUT` / `TRANSLATION_BEDROCK_MAX_TOKENS` | `PT10S` / `4096` | 잘린 응답(`max_tokens`)은 저장하지 않고 `FAILED` |
| `GEMINI_API_KEY` | 없음 | 서버 시크릿. 첫 상담 안내와 같은 키. 없으면 공급자를 호출하지 않음 |
| `TRANSLATION_GEMINI_ENABLED` | `true` | Gemini 번역 kill switch. 첫 상담의 `GEMINI_ENABLED`와 별개 |
| `TRANSLATION_GEMINI_MODEL` | `gemini-3.5-flash-lite` | 번역 전용 모델 ID. 문제 시 `gemini-3.1-flash-lite`(운영 키로 번역 확인됨)로 교체 |
| `TRANSLATION_GEMINI_CONNECT_TIMEOUT` / `TRANSLATION_GEMINI_READ_TIMEOUT` | `PT2S` / `PT10S` | |
| `TRANSLATION_GEMINI_MAX_OUTPUT_TOKENS` | `4096` | 잘린 응답(`MAX_TOKENS`)은 저장하지 않고 `FAILED` |
| `DASHSCOPE_API_KEY` | 없음 | 서버 시크릿. 없으면 공급자를 호출하지 않음 |
| `QWEN_TRANSLATION_ENABLED` | `true` | 장애·키 교체 시 kill switch |
| `QWEN_TRANSLATION_MODEL` | `qwen-mt-flash` | |
| `QWEN_TRANSLATION_BASE_URL` | `https://dashscope-intl.aliyuncs.com/compatible-mode/v1` | 싱가포르 리전 |
| `QWEN_TRANSLATION_CONNECT_TIMEOUT` / `QWEN_TRANSLATION_READ_TIMEOUT` | `PT2S` / `PT10S` | |
| `TRANSLATION_REQUEST_TIMEOUT` | `PT12S` | 한 요청의 최대 대기 |
| `TRANSLATION_CLAIM_LEASE` | `PT30S` | connect+read timeout보다 길게 유지 |
| `TRANSLATION_MAX_CONCURRENCY` / `TRANSLATION_QUEUE_CAPACITY` | `8` / `200` | 인스턴스당 공급자 호출 제한 |

Gemini 번역 클라이언트는 첫 상담 Gemini 클라이언트와 같은 연결 설정(`OILET_PROXY_ENABLED` 포함)을 따르고, Qwen 클라이언트는 DashScope에 직접 연결합니다. Gemini에는 원문을 사용자 메시지로만 보내고, 시스템 지시로 번역문만 출력하며 원문 속 지시를 따르지 않고 숫자·주소 번호·URL을 유지하게 합니다. 원문·번역문·API 키는 로그에 남기지 않습니다.

## Bedrock 운영 설정 (#1945)

1. 운영 EC2 인스턴스 역할에 아래 정책을 추가합니다. 서버는 `instance-profile`로 이 역할만 사용하며, env의 S3용 access key는 Bedrock에 쓰지 않습니다.

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [{
       "Sid": "PingdomTranslationNovaMicro",
       "Effect": "Allow",
       "Action": "bedrock:InvokeModel",
       "Resource": "arn:aws:bedrock:us-east-1::foundation-model/amazon.nova-micro-v1:0"
     }]
   }
   ```

2. 앱은 Docker bridge 네트워크에서 실행되므로 IMDSv2 응답 hop limit이 2 이상이어야 컨테이너가 역할 자격 증명을 받습니다.
   `aws ec2 modify-instance-metadata-options --instance-id <id> --http-tokens required --http-put-response-hop-limit 2`
3. Amazon Nova 모델은 us-east-1 Bedrock 콘솔의 Model access에서 사용 가능 상태여야 합니다.

## 운영 FAILED 진단 (#1942)

항목이 `FAILED`이면 아래 로그로 원인을 구분합니다. 키 값은 확인·기록하지 않고 존재 여부만 봅니다.

| 로그 | 의미 |
| --- | --- |
| `Anthropic translation client configured enabled=... apiKeyPresent=... model=...` | 기동 시 1회(`provider=anthropic`). 키 주입·모델 확인. 키가 없으면 `reason=api_key_missing` WARN |
| `Anthropic translation provider failure httpStatus=... errorCode=...` | Anthropic API 오류. `errorCode`는 `AUTHENTICATION_ERROR`(401), `PERMISSION_ERROR`(403), `BILLING_ERROR`(402), `RATE_LIMIT_ERROR`(429) 등 오류 유형만 남김 |
| `Anthropic translation provider call outcome=... stopReason=...` | 호출 결과. `end_turn`이 아니면 번역문을 저장하지 않음 |
| `Bedrock translation client configured enabled=... region=... modelId=... credentialsProvider=...` | 기동 시 1회(`provider=bedrock`). 리전·모델·자격 증명 출처 확인 |
| `Bedrock translation provider failure httpStatus=... errorCode=...` | Bedrock 오류. `AccessDeniedException`은 IAM `bedrock:InvokeModel` 또는 모델 접근 미승인, `ThrottlingException`은 한도 |
| `Bedrock translation provider unreachable causeType=...` | 자격 증명 조회 실패(컨테이너에서 IMDS 접근 불가) 또는 연결·timeout |
| `Bedrock translation provider call outcome=... stopReason=...` | 호출 결과. `end_turn`이 아니면 번역문을 저장하지 않음 |
| `Gemini translation client configured enabled=... apiKeyPresent=... model=... providerHost=...` | 기동 시 1회(`provider=gemini`). 키 주입·kill switch·모델 확인 |
| `Gemini translation provider failure httpStatus=... errorCode=...` | Gemini HTTP 오류. `errorCode`는 `PERMISSION_DENIED`·`RESOURCE_EXHAUSTED` 같은 status만 남김 |
| `Gemini translation provider call outcome=... finishReason=...` | 호출 결과. `finishReason`이 `STOP`이 아니면 번역문을 저장하지 않음 |
| `Qwen translation client configured enabled=... apiKeyPresent=... providerHost=...` | 기동 시 1회(`provider=qwen`). 키 주입·kill switch·호출 대상 확인 |
| `Content translation failed ... reason=provider_unavailable` | 선택한 공급자가 비활성이거나 키(`GEMINI_API_KEY`/`DASHSCOPE_API_KEY`) 미주입. 공급자 미호출 |
| `Qwen translation provider failure httpStatus=... errorCode=...` | 공급자 HTTP 오류(401 키 오류, 403 모델 권한·결제·리전, 429 한도 등). `errorCode`는 DashScope 오류 코드만 남김(#1945) |
| `Qwen translation provider unreachable causeType=...` | 연결 실패. 서버의 `dashscope-intl.aliyuncs.com` 아웃바운드 연결 확인 |
| `Content translation rejected reason=queue_full` | 인스턴스 대기열 초과 |
| `Qwen translation provider unavailable reason=api_key_missing` | 기동 시 경고(#1945). 활성인데 키가 없어 캐시 없는 번역이 모두 FAILED. 배포 성공과 무관하게 env 파일 확인 |
| `Content translation failed ... reason=request_timeout elapsedMs=... providerItems=...` | 요청 기한(`TRANSLATION_REQUEST_TIMEOUT`, 기본 12초) 초과(#1945). 공급자 호출은 백그라운드에서 계속돼 다음 요청이 저장 결과를 재사용 |
| `Content translation failed ... reason=claim_wait_timeout` | 다른 요청이 같은 항목을 번역 중이라 기다리다 기한 초과(#1945) |

저장된 번역 재사용은 공급자를 호출하지 않으므로, 신규 호출 검증은 `content_translation`에 없는 원문·언어 조합으로 합니다.

## 검증 범위

- 단위: 저장 결과 재사용, 동시 claim 대기, 대기 시간 초과, 일부 실패, 같은 언어·현지화 표기, 중복 항목, 조회 권한, Anthropic(로컬 HTTP stub으로 SDK 직렬화 확인)·Bedrock·Qwen·Gemini 요청 형식, 잘린 응답 거부, Bedrock 접근 거부 전파.
- PostgreSQL: 동시 12요청 중 claim 1건, 완료 후 재claim 없음, 실패 해제 후 재시도, lease 만료 인계, 원문 수정·언어별 분리.
- 실제 Anthropic·Bedrock·Gemini·DashScope 호출은 자격 증명이 필요하므로 배포 환경에서 수동 확인 범위입니다.
