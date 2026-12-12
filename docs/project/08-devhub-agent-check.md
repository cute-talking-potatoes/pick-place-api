# 08. devhub 에이전트 사용 방식

> 기준: 2026-12-12 · hub `dev-agent-hub@05efcdf` (mode: latest, `.devhub/hub.lock`) · last sync 2026-12-09
> 이 문서는 사람용 요약이다. 실제 규칙은 devhub가 생성하는 `CLAUDE.md`·`AGENTS.md`(gitignore 대상)와 `docs/agent-context/`에 있다.

## 요약

지혁 담당 작업(PR #17 일부, #18, #14)은 devhub로 연결한 Claude Code(메인 세션 = 오케스트레이터)가 **작업 기준점 → 구현 → 별도 검증 에이전트 → 리뷰 원장·확인자 투표 → Codex 교차 리뷰(HIGH) → 리뷰 안내 사람 확인 → 품질 게이트** 순서로 진행한다. 게이트가 `GATE: PASSED`일 때만 완료로 보고하고, 결정은 `docs/agent-context/decisions.md`에 남긴다.

## 구성

| 항목 | 내용 |
|---|---|
| hub | `git@github.com:pjh5365/dev-agent-hub.git`, `resolved_sha` `05efcdf`(2026-12-10 `36c93fc` 커밋으로 업데이트) |
| 플랫폼 | Claude Code(`.claude/`), Codex(`.codex/`, `.agents/`) |
| 에이전트 10종 | `backend`·`db`·`frontend`·`security` × `implementation`/`verification` 8종 + `finding-verifier`(리뷰 지적 확인자) + `devlog-interviewer`(개발 기록) |
| Skill 20종 | architecture-review, code-review, cross-model-review, db-review, dependency-scan, devlog-story, docker, injection-xss-ssrf-checklist, korean-comments, mybatis, postgresql, quality-gate, react, review-findings, sast, secrets-scan, security-coding-patterns, spring-boot, sql-dialects, test-strategy |
| 커밋 대상 | `.devhub/hub.lock`, `.devhub/overlay/`(비어 있음), `docs/agent-context/`(context·decisions·reviews·증거 JSON) |
| gitignore 대상 | `CLAUDE.md`, `AGENTS.md`, `.mcp.json`, `.claude/`, `.codex/`, `.agents/`, `.devhub/generated.json`, `.devhub/devlog/` 등. 증거 로그 `*.log`도 일반 `*.log` 규칙으로 무시된다 |
| 프로젝트 설정 | `docs/agent-context/project-context.md`(스택·명령·위험 경로), `gate-policy.json`은 없음(해당 없음 선언·위험도 예외 없음) |

## 작업 흐름

```mermaid
flowchart TD
    A[요구 정리·위험도 판정<br/>LOW/MEDIUM/HIGH] --> B[작업 기준점<br/>findings.py snapshot --round 0]
    B --> C[구현<br/>직접 또는 implementation 에이전트에 위임 계약]
    C --> D[바닥 위험도 확인<br/>risk_tier.py: 바뀐 파일 경로 × 위험 경로]
    D --> E[검증 에이전트 호출<br/>backend/security/db-verification, 새 컨텍스트]
    E --> F[리뷰 원장 기록<br/>findings.py add]
    F --> G[finding-verifier 투표<br/>HIGH는 2명]
    G --> H{HIGH?}
    H -->|예| I[Codex 교차 리뷰<br/>cross_review.py]
    H -->|아니오| J
    I --> J{확인된 finding?}
    J -->|있음| C
    J -->|없음| K[check_gate.py → 승인 토큰]
    K --> L[리뷰 안내 작성·등록<br/>reviews/task_id.md, devhub review]
    L --> M[사람이 모든 항목 체크 → '다 봤어'<br/>findings.py approve]
    M --> N[GATE: PASSED → decisions.md·devhub log]
```

### 1. 작업 기준점 (round 0)

코드·설정을 바꾸는 작업은 첫 수정 전에 `findings.py snapshot --task <task_id> --round 0`으로 기준점을 찍는다. 이후 "이번 작업이 바꾼 파일"과 리뷰 범위는 이 기준점과 비교해 정한다. 한 번에 한 작업만 열 수 있고, 끝나지 않은 작업이 있으면 끝낼지·보류(`park`)·그만둘지(`abandon`)를 사용자에게 묻는다. 예: #18은 옛 브랜치 기준 `rest-api-cleanup`과 cross-review가 막힌 `issue18-rest-api`를 사용자 승인으로 abandon하고 `issue18-rest-api-v2`로 다시 시작했다.

### 2. 위험도와 바닥 위험도

- 위험도 표: LOW(문구·테스트만), MEDIUM(신규 API·쿼리·설정·의존성), HIGH(인증·인가, DB 마이그레이션, 동시성·트랜잭션, 비밀정보 등).
- `risk_tier.py`가 바뀐 파일 경로로 **바닥 위험도**를 정한다. hub 기본 규칙 + `project-context.md`의 "위험 경로"(인증·인가, JPA 엔티티, `docs/database/**`, 파일 업로드 → HIGH). 바닥보다 낮게 판정하면 게이트가 `risk-floor: too-low`로 막는다.
- 위험 경로 glob이 프로젝트 기준 전체 경로가 아니어서 실제 파일에 매칭되지 않던 문제는 이슈 #27에서 정리 중이다(#14 1단계 결정 기록).

### 3. 검증 에이전트

구현 에이전트의 자기평가는 믿지 않고, 같은 위임 계약을 **새 컨텍스트의 검증 에이전트**에 넘긴다. 위험도별 필수 검사:

| 검사 | LOW | MEDIUM | HIGH | 이 프로젝트의 실행 방법 |
|---|---|---|---|---|
| `unit-tests` | ✅ | ✅ | ✅ | `./gradlew --no-daemon test` |
| `lint` | ✅ | ✅ | ✅ | `./gradlew --no-daemon checkstyleMain checkstyleTest` |
| `build` | ✅ | ✅ | ✅ | `./gradlew --no-daemon build -x test` |
| `integration-tests` | | ✅ | ✅ | H2 `*IntegrationTest` |
| `api-contract-tests` | | ✅ | ✅ | MockMvc 컨트롤러 테스트 |
| `dependency-scan` | | ✅ | ✅ | trivy(bootJar). 기존 취약점(#24)으로 #18·#14에서 사용자 승인 waive |
| `sast`, `secrets-scan`, `injection-review` | | | ✅ | security-verification. secrets-scan은 커밋 안 된 `docs/project/`·증거·테스트 fixture 오탐으로 waive |
| `concurrency-review` | | | ✅ | backend-verification 체크리스트 |
| `db-review` | SQL 변경 시 | | | db-verification (`docs/database/*.sql`을 바꾼 #14 1·2·4단계) |

`PickPlaceApiApplicationTests`는 localhost MySQL을 써서 에이전트가 실행하지 않는다. 에이전트는 테스트용으로 띄운 DB(H2 등) 외에는 접속하지 않고, 실DB 확인이 필요하면 SQL을 사람에게 준다(`issue-14.sql`의 사전·사후 조회).

### 4. 리뷰 원장과 확인자

- 검증 에이전트가 낸 finding은 오케스트레이터가 `docs/agent-context/evidence/<task_id>/findings.json`(원장)에 그대로 기록한다. finding이 없어도 회차마다 `[]`를 기록한다.
- critical·important finding은 `finding-verifier`가 확인한다(LOW·MEDIUM 1명, HIGH 2명, 서로 다른 새 컨텍스트). 확인된(introduced) finding만 구현 쪽으로 돌려보내고, 기각된 것은 보내지 않는다. 자동 수정-재검증은 최대 2회다.
- 결과 예: `issue14-reactions`는 Codex 지적 6건 중 5건 확인·1건 기각, `issue14-recommend`는 3건 모두 기각, `issue14-admin`은 5건 중 3건 확인·2건 기각.

### 5. Codex 교차 리뷰 (HIGH)

HIGH 작업은 1회차에 `cross-model-review` Skill의 `cross_review.py`로 **지금 런타임과 다른 모델(Codex)** 이 round 0 이후 변경 전체를 읽기 전용으로 리뷰한다. 결과는 원장에만 기록되고, 다른 finding과 같이 확인자 투표를 거친다. 리뷰가 없으면 게이트가 `cross-review: missing`으로 막는다(사용자 승인으로만 waive). #18의 Codex 지적 2건(기존 오류 응답 빈틈)은 확인 후 2회차에서 함께 고쳤다.

### 6. 리뷰 안내와 사람 확인 (MEDIUM 이상)

- 게이트가 승인 토큰을 내면 오케스트레이터가 `docs/agent-context/reviews/<task_id>.md`를 쓰고 `findings.py guide`로 등록한다. 기능별 동작, `파일:함수` 흐름, 테스트, "꼭 직접 확인할 곳" 1~7개(코드 조각 포함 체크박스)를 담는다.
- 사람이 문서나 `devhub review <task_id>` 창에서 모든 항목을 체크하고 확인했다고 말하면 `findings.py approve`로 기록한다. 체크박스는 사람만 체크한다. 승인 뒤 코드가 바뀌면 승인이 무효(stale)가 된다. `user-approval`은 waive할 수 없다.
- 현재 리뷰 안내: `pr17-review-fixes`, `issue18-rest-api-v2`, `issue14-tags-search`, `issue14-reactions`, `issue14-recommend`, `issue14-admin`.

### 7. 게이트와 기록

- `check_gate.py --task <task_id> --tier <위험도> [--require db-review]`의 마지막 줄이 `GATE: PASSED`이고, 모든 검증 에이전트가 PASSED이고, 열린 critical·important가 없을 때만 PASSED다.
- PASSED 뒤에 `decisions.md`(배경·결정·대안·후속·waive·증거 경로)와 `devhub log add`(개발 기록)를 쓴다. 개발 기록(`.devhub/devlog/`)은 gitignore 대상이라 worktree를 지우면 사라지므로 메인 체크아웃에서 기록한다.

## 작업별 결과

| task_id | 이슈/PR | 위험도 | 재시도 | Codex 교차 리뷰 | 결과 | 사용자 승인 waive |
|---|---|---|---|---|---|---|
| `devhub-smoke-baseline` | 연결 점검 | LOW | – | – | UNVERIFIED(lint 없음, 당시) | 없음 |
| `issue14-cleanup` | 테스트 자산 정리 | LOW | – | – | PASSED | 없음 |
| `place-file-hardening` | PR #17 | HIGH | 1 | – | PASSED (116 테스트) | api-contract-tests, dependency-scan, sast |
| `place-detail-api` | PR #17 | MEDIUM | – | – | PASSED (128) | dependency-scan |
| `place-photo-manage` | PR #17 | HIGH | 0 | – | PASSED (148) | dependency-scan, sast |

> 위 5개(devhub-smoke-baseline ~ place-photo-manage)는 작업 기준점 기록 방식이 생기기 전에 끝난 작업이라 `devhub progress`가 완료를 판정하지 못했다. 2026-12-12에 증거 폴더를 삭제해 목록에서 정리했다. 결과는 decisions.md와 PR #17에 남아 있다.
| `pr17-review-fixes` | PR #17 | MEDIUM | – | – | PASSED | – |
| `issue18-rest-api-v2` | #18 / PR #25 | HIGH | 1 | 지적 2건 확인·수정 | PASSED (194) | dependency-scan(#24), secrets-scan(오탐) |
| `issue14-tags-search` | #14 / PR #26 | HIGH | 1 | 있음(공백 keyword 지적 기각) | PASSED, db-review passed | dependency-scan, secrets-scan |
| `issue14-reactions` | #14 / PR #26 | HIGH | 1 | 6건 중 5 확인·1 기각 | PASSED, db-review passed | dependency-scan, secrets-scan |
| `issue14-recommend` | #14 / PR #26 | HIGH | 0 | 3건 모두 기각 | PASSED | dependency-scan, secrets-scan |
| `issue14-admin` | #14 / PR #26 | HIGH | 1 | 5건 중 3 확인·2 기각 | PASSED, db-review passed (389 실행) | dependency-scan(#24), secrets-scan(오탐) |

증거: `docs/agent-context/evidence/<task_id>/`(`summary.json`, `gate.json`, `findings.json`, `snapshots.json` 커밋, `*.log`는 로컬에만), 결정: `docs/agent-context/decisions.md`.

## 남은 주의 사항

| # | 내용 | 영향 | 제안 |
|---|---|---|---|
| W1 | `dependency-scan`이 #24(기존 취약점) 때문에 매 작업 waive된다 | 새 의존성 취약점도 같이 가려질 수 있다 | #24 처리 후 waive 없이 다시 통과시키기 |
| W2 | `secrets-scan`이 커밋 안 된 `docs/project/`의 예시 값과 테스트 fixture를 오탐해 매번 waive됐다 | 진짜 유출을 놓칠 위험 | 이슈 #27로 예시 값을 자리표시자로 바꿨다. 다음 HIGH 작업에서 waive 없이 통과하는지 확인 |
| W3 | 증거 로그 `*.log`가 `.gitignore` 일반 규칙에 걸려 커밋되지 않는다 | PR 본문이 가리키는 로그를 다른 사람이 볼 수 없다 | 정책 결정 필요(→ [07](07-open-questions.md) Q19) |
| W4 | `postgresql`·`mybatis`·`react` Skill이 연결돼 있지만 이 프로젝트는 MySQL·JPA·백엔드 전용이다 | `project-context.md`에 "MySQL과 다른 부분은 적용하지 않는다"고 적어 당장은 문제없다 | `sql-dialects` Skill 활용, 필요 시 overlay로 제외 |
| W5 | 팀원 작업(PR #22·#23)은 devhub 게이트를 거치지 않는다 | 검증 기준이 사람마다 다르다 | 팀 합의 필요(→ Q33) |
| W6 | 동시성 검증이 H2에만 의존한다 | `concurrency-review`가 통과해도 InnoDB 동작은 미검증 | MySQL Testcontainers(→ [06](06-known-issues-and-todos.md) #7) |

## 다시 점검하는 방법

```bash
devhub status                                   # 생성 파일 drift 확인
devhub progress                                 # 열린 task·기능 진행 상황
python3 .claude/skills/quality-gate/scripts/check_gate.py \
  --task issue14-admin --tier HIGH --require db-review   # 기록된 증거 재판정
devhub review issue14-admin                     # 리뷰 안내 보기
```

## 변경 이력

- 2026-10-23판: devhub 0.1.0, hub `adc924fe`, 에이전트 6종·Skill 13종 연결 점검과 `backend-verification` 스모크 테스트(72/72, lint 없음으로 UNVERIFIED) 결과를 적었다. 그때의 주의 사항 중 W1(린트 없음)은 Checkstyle 도입(2026-11-02)으로, W2·W3(플러그인 Skill 이름·manifest)은 hub 업데이트(2026-11-03, `superpowers:<이름>` 형식)로 해소됐다. W4(postgresql Skill)·W5(gitignore 블록)는 위 W4와 Q18로 이어진다.
