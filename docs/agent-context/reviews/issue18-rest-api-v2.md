# 리뷰 안내 — issue18-rest-api-v2 (#18 RESTful 경로·camelCase 통일)

- 위험도: HIGH · 확인 토큰: 53aae0af55d1
- 한 줄 요약: 장소·인증 API 경로를 RESTful 규칙(복수형, kebab-case, 조회는 GET, 404/400 구분)과 JSON camelCase로 통일했고, 검증에서 나온 오류 응답 빈틈 2건(F1·F2)도 함께 고쳤다.

## 구현한 기능
1. 장소 API가 `/api/places`로 바뀌고, 등록은 201 Created + `Location: /api/places/{plSrl}`를 돌려준다.
   - 흐름: `PlaceController.java:createPlace` → `PlaceService.java:createPlace` → `ApiResponse.java:created`
   - 테스트: `PlaceControllerTest.java:장소를_등록하면_201과_Location...`
2. 지도 조회가 `GET /api/places?swLat=&swLng=&neLat=&neLng=`로 바뀌었다(누락·타입 오류·NaN·범위 밖은 400).
   - 흐름: `PlaceController.java:findPlacesInMap` → `MapBound` → `PlaceService.java:findPlacesInMap`
   - 테스트: `PlaceControllerTest.java:지도영역을_쿼리파라미터로_GET_조회하면_...`
3. 사진 표시가 `GET /api/places/{plSrl}/photos/{photoFileSrl}`이고 그 장소의 사진만 찾는다. 다른 장소 사진 번호나 디스크 원본이 없으면 404.
   - 흐름: `PlaceController.java:displayPhoto` → `PlaceService.java:displayPhoto` → `PhotoFileRepository.java:findByPhotoFileSrlAndPlaceWithFile` → `FileDownloadService.java:displayImage`
   - 테스트: `PlaceServiceTest.java`, `PlaceDetailIntegrationTest.java`(H2), `PlaceControllerTest.java`
4. 회원가입이 `POST /api/auth/sign-up`, 인증 JSON 필드가 camelCase(`userId`, `passwordConfirm`)로 바뀌었다. 옛 `/signup`은 401, snake_case 입력은 400.
   - 흐름: `SecurityConfig.java:filterChain` → `AuthController.java:signUp` → `SignUpRequest`
   - 테스트: `AuthControllerApiTest.java`
5. 장소·사진 없음은 404, 경로 변수 타입 오류·필수 쿼리 파라미터·multipart `request` 파트 누락은 공통 형식 400(고정 메시지, 입력값 미노출).
   - 흐름: `GlobalExceptionHandler.java:handleMissingParameter|handleMissingPart|handleTypeMismatch` → `GlobalExceptionHandler.java:badRequest`
   - 테스트: `PlaceControllerTest.java:장소등록에서_request파트가_빠지면_400_공통에러응답을_반환한다` 외

## 꼭 직접 확인할 곳
- [x] `src/main/java/talkingpotatoes/pickplaceapi/global/config/SecurityConfig.java:46-56` — 공개 경로가 `/api/auth/login`, `/api/auth/sign-up`(POST)만인지, 옛 `/signup`이 열려 있지 않은지 (이유: 인증·인가 설정, 위험도 바닥 HIGH 근거)
  ```diff
  @@ -46,7 +46,7 @@
                   .authorizeHttpRequests(authorize -> authorize
                           // 로그인 전 접근이 필요한 인증 엔드포인트만 공개한다.
                           .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
  -                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/signup").permitAll()
  +                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/sign-up").permitAll()
                           .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                           // 나머지 인증 관련 조회/변경 API 는 로그인 세션이 필요하다.
                           .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/file/repository/PhotoFileRepository.java:55-66` — 사진 조회가 `photoFileSrl AND place`로 장소 범위에 묶였는지 (이유: 다른 장소 사진을 번호만 바꿔 보는 IDOR 방지 쿼리)
  ```diff
         * </pre>
         */
        @Query("""
                    SELECT pf
                    FROM PhotoFile pf
                    JOIN FETCH pf.file
                    WHERE pf.photoFileSrl = :photoFileSrl
                      AND pf.place = :place
                """)
        Optional<PhotoFile> findByPhotoFileSrlAndPlaceWithFile(
                @Param("photoFileSrl") Long photoFileSrl,
                @Param("place") Place place
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/service/PlaceService.java:142-159` — 디스크 원본 부재(ERR_FILE_NOT_EXIST)만 404로 바꾸고 다른 파일 예외는 그대로 전파하는지 (이유: 검증 중 에이전트가 고친 동작, 요구에 없던 결정)
  ```diff
  @@ -138,10 +139,23 @@
           return new PlaceDetailResponse(place, photoFiles, isOwner);
       }
   
  -    public Resource displayPhoto(Long photoFileSrl, HttpHeaders headers) {
  -        PhotoFile photoFile = photoFileRepository.findByPhotoFileSrlWithFile(photoFileSrl)
  -                .orElseThrow(() -> new PlaceException(ERR_PLACE_NOT_FOUND));
  -        return fileDownloadService.displayImage(photoFile.getFile(), headers);
  +    /**
  +     * 장소 사진을 화면 표시용 리소스로 조회한다. 사진은 해당 장소 범위 안에서만 찾는다(다른 장소 사진 번호·원본 파일 부재면 404).
  +     */
  +    @Transactional(readOnly = true)
  +    public Resource displayPhoto(Long plSrl, Long photoFileSrl, HttpHeaders headers) {
  +        Place place = getPlace(plSrl);
  +        PhotoFile photoFile = photoFileRepository.findByPhotoFileSrlAndPlaceWithFile(photoFileSrl, place)
  +                .orElseThrow(() -> new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND));
  +        try {
  +            return fileDownloadService.displayImage(photoFile.getFile(), headers);
  +        } catch (FileException exception) {
  +            // 사진 행은 있으나 디스크 원본이 없으면 공통 코드(400) 대신 404로 응답한다. 그 외 파일 예외는 그대로 전파한다.
  +            if (ERR_FILE_NOT_EXIST.name().equals(exception.getCode())) {
  +                throw new PlaceException(ERR_PLACE_PHOTO_NOT_FOUND);
  +            }
  +            throw exception;
  +        }
       }
   
       private Place getPlace(Long placeId) {
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/global/api/GlobalExceptionHandler.java:52-76` — 새 400 처리기 3개가 고정 메시지만 내려주는지, multipart 파트 누락 처리기가 전역 적용되는 것이 괜찮은지 (이유: 모든 컨트롤러의 오류 응답에 영향)
  ```diff
  @@ -46,10 +50,34 @@
           return ResponseEntity.badRequest().body(ApiResponse.error("요청 본문 또는 입력값 형식이 올바르지 않습니다.", null));
       }
   
  +    /** 필수 쿼리 파라미터 누락을 공통 에러 형식의 400으로 바꾼다. */
  +    @ExceptionHandler(MissingServletRequestParameterException.class)
  +    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException exception) {
  +        return badRequest(ExceptionCode.ERR_REQUEST_MISSING_PARAMETER);
  +    }
  +
  +    /** 필수 multipart 파트(@RequestPart) 누락을 공통 에러 형식의 400으로 바꾼다. */
  +    @ExceptionHandler(MissingServletRequestPartException.class)
  +    public ResponseEntity<ApiResponse<Void>> handleMissingPart(MissingServletRequestPartException exception) {
  +        return badRequest(ExceptionCode.ERR_REQUEST_MISSING_PARAMETER);
  +    }
  +
  +    /** 경로 변수·쿼리 파라미터 타입 불일치(/api/places/abc 등)를 공통 에러 형식의 400으로 바꾼다. */
  +    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  +    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
  +        return badRequest(ExceptionCode.ERR_REQUEST_TYPE_MISMATCH);
  +    }
  +
       @ExceptionHandler(IllegalArgumentException.class)
       public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException exception) {
           // 엔티티 생성 규칙 위반 같은 잘못된 입력 계열 예외는 400 으로 처리한다.
           return ResponseEntity.badRequest()
                   .body(ApiResponse.error(exception.getMessage(), null));
       }
  +
  +    /** 사용자 입력값을 메시지에 넣지 않고 예외 코드의 고정 메시지만 내려준다. */
  +    private ResponseEntity<ApiResponse<Void>> badRequest(ExceptionCode code) {
  +        return ResponseEntity.status(code.getStatus())
  +                .body(ApiResponse.error(code.name(), code.getKorErrorMessage(), null));
  +    }
   }
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/place/controller/PlaceController.java:40-110` — 경로·HTTP 메서드·상태 코드가 웹 연동 계약과 맞는지 (이유: pick-place-web이 이 경로로 바꿔야 하는 외부 계약 변경)
  ```diff
  @@ -36,27 +37,38 @@
    */
   @RestController
   @RequiredArgsConstructor
  -@RequestMapping("/api/place")
  +@RequestMapping("/api/places")
   public class PlaceController {
   
       private final PlaceService placeService;
   
  -    @PostMapping("/map")
  -    public ResponseEntity<ApiResponse<List<PlaceMarkerResponse>>> findPlacesInMap(@RequestBody MapBound mapBound) {
  +    /** 지도 화면 사각형 영역 안의 장소 마커를 조회한다. 좌표 검증은 MapBound 생성자가 맡는다. */
  +    @GetMapping
  +    public ResponseEntity<ApiResponse<List<PlaceMarkerResponse>>> findPlacesInMap(
  +            @RequestParam Double swLat,
  +            @RequestParam Double swLng,
  +            @RequestParam Double neLat,
  +            @RequestParam Double neLng
  +    ) {
  +        MapBound mapBound = new MapBound(swLat, swLng, neLat, neLng);
           return ApiResponse.ok(SUC_PLACE_FIND, placeService.findPlacesInMap(mapBound));
       }
   
  +    /** 장소 상세를 조회한다. */
       @GetMapping("/{plSrl}")
       public ResponseEntity<ApiResponse<PlaceDetailResponse>> findPlaceDetail(@PathVariable Long plSrl) {
           return ApiResponse.ok(SUC_PLACE_FIND, placeService.findPlaceDetail(plSrl));
       }
   
  +    /** 장소를 등록하고 201 Created와 생성된 장소 경로(Location)를 돌려준다. */
       @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
       public ResponseEntity<ApiResponse<PlaceCreateResponse>> createPlace(
               @RequestPart("request") PlaceRequest request,
               @RequestPart(value = "files", required = false) List<MultipartFile> files
       ) {
  -        return ApiResponse.ok(SUC_PLACE_CREATE, placeService.createPlace(request, files));
  +        PlaceCreateResponse response = placeService.createPlace(request, files);
  +        URI location = URI.create("/api/places/" + response.plSrl());
  +        return ApiResponse.created(location, SUC_PLACE_CREATE, response);
       }
   
       @PatchMapping(value = "/{plSrl}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @@ -86,10 +98,14 @@
           return ApiResponse.ok(SUC_PLACE_PHOTO_DELETE);
       }
   
  -    @GetMapping("/photos/{photoFileSrl}")
  -    public ResponseEntity<Resource> displayPhoto(@PathVariable Long photoFileSrl) {
  +    /** 장소에 속한 사진 한 장을 이미지로 내려준다. 다른 장소의 사진 번호면 404. */
  +    @GetMapping("/{plSrl}/photos/{photoFileSrl}")
  +    public ResponseEntity<Resource> displayPhoto(
  +            @PathVariable Long plSrl,
  +            @PathVariable Long photoFileSrl
  +    ) {
           HttpHeaders headers = new HttpHeaders();
  -        Resource resource = placeService.displayPhoto(photoFileSrl, headers);
  +        Resource resource = placeService.displayPhoto(plSrl, photoFileSrl, headers);
   
           return ResponseEntity.ok()
                   .headers(headers)
  ```
- [x] `src/main/java/talkingpotatoes/pickplaceapi/user/dto/SignUpRequest.java:15-40` — `@JsonProperty` 제거로 `userId`·`passwordConfirm`이 되었는지 (이유: 웹 #6의 VITE_AUTH_CONTRACT=camelCase로 전환해야 하는 계약 변경, 테스트로 못 잡는 연동)
  ```diff
  @@ -16,7 +14,6 @@
   @Getter
   public class SignUpRequest {
   
  -    @JsonProperty("user_id")
       @NotBlank(message = "사용할 아이디를 입력해 주세요.")
       @Size(max = 50, message = "아이디는 50자 이하로 입력해 주세요.")
       @Pattern(regexp = "^[a-z0-9]+$", message = "아이디는 영문 소문자와 숫자만 사용할 수 있습니다.")
  @@ -38,7 +35,6 @@
       )
       private String password;
   
  -    @JsonProperty("password_confirm")
       @NotBlank(message = "비밀번호 확인을 입력해 주세요.")
       private String passwordConfirm;
   }
  ```

## 훑어보면 되는 곳
- `ExceptionCode.java`: 장소·사진 없음 NOT_FOUND, `ERR_REQUEST_*` 추가 (main의 `ERR_PLACE_HAS_REFERENCES` 409 유지)
- `MapBound.java`, `PlaceMarkerResponse.java`, `AuthRequest.java`, `AuthResponse.java`, `ApiResponse.java`: DTO·응답 헬퍼 정리
- 테스트: `PlaceControllerTest`, `PlaceServiceTest`, `PlaceDetailIntegrationTest`, 새 `AuthControllerApiTest`
- `.devhub/hub.lock`: devhub 동기화 SHA만 변경

## 자동으로 확인한 것
- unit-tests: passed (place·file·global·user 패키지, 194건, `PickPlaceApiApplicationTests`는 localhost MySQL을 써서 제외)
- lint: passed (checkstyleMain·checkstyleTest)
- build: passed (`build -x test`)
- integration-tests: passed (H2 MySQL 모드 `*IntegrationTest`)
- api-contract-tests: passed (MockMvc 컨트롤러 테스트)
- concurrency-review: passed (쓰기 경로·락 변경 없음)
- sast: passed (semgrep p/default, 0건)
- injection-review: passed
- dependency-scan: waived — 기존 Spring Boot 4.0.3 의존성 취약점 37건(F3, pre-existing), 별도 이슈로 처리 (사용자 승인)
- secrets-scan: waived — 테스트 fixture·커밋 안 된 docs/evidence 오탐 (사용자 승인)
- cross-review: Codex 리뷰 2건(F1·F2) → 확인자 2명 확인 → 2회차에서 해결
- 리뷰 원장: F1 해결, F2 해결, F3 기존 문제(별도 이슈)

## 에이전트가 정한 것
- 기존 #18 WIP를 최신 main 위의 새 `feature/#18`로 옮기고, 충돌은 main의 409·본문 파싱 400 처리기를 유지하는 쪽으로 합침 — 옛 브랜치는 이미 #17로 squash됨 — 틀리면 main 동작 회귀(테스트로 확인)
- F1·F2는 pre-existing이었지만 이번 이슈 기준(404/공통 400)의 빈틈이라 함께 고침 — 범위가 조금 넓어짐 — 되돌리기 쉬움
- 다른 400 처리기(검증 실패·본문 파싱·IllegalArgument)의 code가 null인 문제는 이번에 고치지 않음 — 응답 형식 전반을 바꾸는 일이라 별도 범위 — 400끼리 형식이 조금 다르게 남음
