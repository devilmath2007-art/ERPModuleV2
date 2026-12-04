# 기존 기능과 React 전환 대응표

| 영역 | 실제 원본 규칙 | React / REST 대응 |
| --- | --- | --- |
| 공통 | 메인, 공통 메뉴 | Thymeleaf index/navigation, 관리 메뉴는 세 React 진입점 |
| DEPT | CRUD, 번호 1~99, 부서명 14·지역 13 UTF-8 바이트, 번호 중복 blur 확인, EMP 소속 삭제 제한 | Dept.jsx / deptApi.js / DeptRestController / 기존 DeptService |
| EMP | CRUD, 번호 1~9999 및 등록 시 번호 중복 거부, 이름 필수·10바이트, 직무 선택·9바이트, 관리자 선택·1~9999, 급여·수당 선택·0~99999.99 소수 2자리, 입사일 선택·연도 1~9999, 부서 필수·존재 확인 | Emp.jsx / empApi.js / EmpRestController / 기존 EmpService |
| EMP2 | CRUD, 자동 번호 EMP2_SEQ, 이름 필수·50바이트, 점수 정수 0~1000000000, 일시 필수·연도 1~9999, 초 단위 정규화 | Emp2.jsx / emp2Api.js / Emp2RestController / 기존 Emp2Service |
| EMP2 통계 | 시작·종료일 포함, 역전 기간 거부, 이름별 묶음, NULL 점수 평균 제외, 소수 2자리 HALF_UP, sum/average 미달은 엄격한 미만, 평균 판정 반올림 전 비교, 전체 합계는 기간 전체 | 기존 findAll/statistics 재사용, React 기간·기준·임계값 입력과 통계 표 |
| EMP2 CSV | UTF-8/BOM, NAME·POINT·SCORE_DATE 헤더, NO 미입력, 날짜 또는 일시, 인용 CSV, 전체 검증 후 저장, 한 행 오류 시 전체 취소, 파일/DB 이름·점수·일시 조합 중복 거부 | multipart API → 기존 importCsv, React 결과·행 오류 표시, 모의 테스트만 수행 |
| 중복 규칙 | EMP는 등록 시 번호 중복 검증, EMP2 이름 단독/날짜 단독 유일성 규칙 없음 | DEPT·EMP 번호 확인 API, 수정 시 자기 번호 확인 제외; EMP2 이름 중복 제약을 추가하지 않음 |
| 검증 시점 | 입력 중 길이·형식, blur 필수값 확인, 저장 전체 확인, DEPT 중복 확인 중 제출 차단 | React onChange/onBlur/저장 재검증, 오래된 중복 응답 무시, 서버 Service 검증 유지 |

최종 URL은 `/`, `/DeptSelectView`, `/EmpSelectView`, `/Emp2SelectView`다.
기존 `/dept`, `/emp`, `/emp2` Controller와 템플릿은 비교용으로 보존한다.
기본 실행에서는 이들 Controller를 비활성화하며 기존 화면 테스트에서만
`hr.legacy-views-enabled=true`로 활성화한다. 별도 프로필이나 DB 설정은 추가하지 않는다.
기존 서비스·엔티티·리포지토리는 변경하지 않는다.

## 최종 구현과 검증

- EMP2 요청은 Controller의 ScoreRequest에서 JSON 토큰을 보존한 뒤 정수 여부와 범위를 검사한다. 소수 숫자·소수 문자열·비숫자·NULL·누락은 400이며 Service에 전달하지 않는다. Entity/Service/Repository는 그대로다.
- 부서·사원·점수 관리의 Axios 통신은 각 api 파일에 모았다. Emp.jsx와 Emp2.jsx는 입력 중 검증, blur, 저장 재검증, CRUD 모달, 오류 표시를 제공한다. DEPT·EMP 중복 확인 중에는 저장을 차단하며 오래된 응답은 무시한다.
- EMP2의 기간 검색·통계·CSV는 기존 Service를 호출한다. 이름/날짜 단독 유일성 규칙을 추가하지 않았다. 합계는 기존 BigDecimal 계산을 유지하며 평균은 소수 둘째 자리까지 표시한다.
- 공통 메뉴는 Thymeleaf navigation 한 곳에서 관리한다. ReactViewController가 Vite manifest의 JS/CSS를 읽어 Thymeleaf react.html에 연결한다. 기존 관리 Controller는 기존 화면 회귀 테스트에서만 활성화한다.
- 기존 Java 테스트를 삭제하거나 비활성화하지 않았다. 최종 Java 56건, JavaScript 21건 통과. React 및 Gradle WAR 빌드 성공.
- 브라우저에서 세 관리 화면, EMP 필수/범위/바이트 오류, EMP·DEPT blur 중복검증, EMP2 소수 차단, 목록과 통계, 최종 공통 메뉴를 확인했다.
- 실제 Oracle INSERT/UPDATE/DELETE 및 CSV 업로드는 수행하지 않았다. 쓰기 동작은 Mock 기반으로 검증했다. 실제 DB 쓰기·업로드 검증은 사용자 승인 대기다.

재검증 명령: 프로젝트 루트에서 `gradlew.bat test`, `gradlew.bat build`, `front`에서 `npm.cmd test`, `npm.cmd run build`.
React를 수정한 뒤에는 `front/dist`의 파일과 `.vite` 폴더를 `src/main/resources/static/react`에 복사하고 WAR를 다시 빌드한다.
