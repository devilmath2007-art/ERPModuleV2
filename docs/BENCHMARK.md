# ERP 업무 벤치마크 — 9-1

확인일2026-12-05. 비교 기준 Odoo19.0 공식 사용자 문서. 설치·실행 검증이 아닌 문서 조사다. Odoo의 최신 버전 전체/Community 제공 여부/특정 국가 급여 준수를 검증했다고 해석하지 않는다. 링크 일부의 직접 열기가 실패하여 공식 도메인의 검색 인덱스 본문으로 확인했다. 버전이 같은 외부 미러와 비공식 플러그인 설명은 근거로 쓰지 않았다.

## 공식 확인과 ERPModule 설계의 구분

| 영역 | 공식 문서에서 확인한 내용 | EMP3 적용 후보·자체 확장 | 출처 |
| --- | --- | --- | --- |
| Employees | 직원의 부서·관리자·근무정보 및 역량 | 업무 직원ID와 로그인 계정 분리, 시점 이력 | [Employees](https://www.odoo.com/documentation/19.0/applications/hr/employees/new_employee.html) |
| Departments | 관리자·상위 부서, 부서 목록/계층 보기 | 독립 부서/직원 그래프, 유효기간 | [Departments](https://www.odoo.com/documentation/19.0/applications/hr/employees/departments.html) |
| Organization Chart | 부서 계층의 펼치기/접기·인원·상세 진입, 직원 양식의 조직 관계 | 두 종류 조직도·검색·확대/축소·과거 시점·권한별 숨김은 EMP3 요구로 별도 설계 | [부서 조직도](https://www.odoo.com/documentation/19.0/applications/hr/employees/departments.html), [직원 조직 관계](https://www.odoo.com/documentation/19.0/applications/hr/employees/new_employee.html) |
| Appraisals | 자기평가·관리자 피드백·면담·최종 평가·완료 후 잠금/재개 | 이의 제기·정정 버전·직무 책임 기반 평가 | [평가 수행](https://www.odoo.com/documentation/19.0/applications/hr/appraisals/new_appraisals.html) |
| Goals | 목표 라이브러리·직원 배정·진척·기한·역량 연계 | 정량 실적·목표 버전·근거와 계산 분리 | [Goals](https://www.odoo.com/documentation/19.0/applications/hr/appraisals/goals.html) |
| Appraisal Templates | 기본 및 별도 평가 질문 템플릿 |20영역 공통 항목 사전·계산/정책 버전은 자체 확장 | [Templates](https://www.odoo.com/documentation/19.0/applications/hr/appraisals/appraisal_templates.html) |
| 360 Feedback | 동료에게 피드백 요청·기한·응답/결과 확인 | 익명성·최소 응답 수·제척/편향 검토는 별도 정책 후보 | [360 Feedback](https://www.odoo.com/documentation/19.0/applications/hr/appraisals/360.html) |
| Skills | 확정 평가 이후 역량 변화·기간/직원/종류별 보고 | 교육 이수와 실제 역량 증빙 분리·직무별 기대 수준 | [Skills evolution](https://www.odoo.com/documentation/19.0/applications/hr/appraisals/skills_evolution.html) |
| Payroll | 근무시간·계약·급여 규칙/구조·수당/공제·명세 연계 | 연봉/총인건비 비교, 실제 지급·발생·표준비용 구분. 법정 급여 엔진 복제는 범위 밖 | [Payroll](https://www.odoo.com/documentation/19.0/applications/hr/payroll.html), [Salaries](https://www.odoo.com/documentation/19.0/applications/hr/payroll/salaries.html) |
| Timesheets | 프로젝트 허용 설정·일/기간별 시간·조회/승인 권한 | 인건비 풀과 시간 배부·중복 방지·부분 기간 | [Timesheets](https://www.odoo.com/documentation/19.0/applications/services/timesheets.html) |
| Project | 프로젝트별 접근 범위·관련 업무 자료, 작업 의존 관계 | 프로젝트 성과 원장과 개인 기여 배분 | [Project management](https://www.odoo.com/documentation/19.0/applications/services/project/project_management.html), [Task dependencies](https://www.odoo.com/documentation/19.0/applications/services/project/tasks/task_dependencies.html) |
| Project Profitability | 프로젝트/분석 계정에 연결된 수익·비용과 청구 상태 | 프로젝트 이익=개인 기여가 아님. 인건비 이중 공제 방지·기여 추정 근거 관리 | [Profitability](https://www.odoo.com/documentation/19.0/applications/services/project/project_management/project_profitability.html) |
| Appraisal Analysis | 부서·등급별 평가 보고 및 완료/팀 필터 | 실적/기본값/결측 비율·모델별 비교·공개 범위 검증 | [Appraisal analysis](https://www.odoo.com/documentation/19.0/applications/hr/appraisals/appraisal_analysis.html) |

실무 평가의 참고: [CIPD Performance management](https://www.cipd.org/en/knowledge/factsheets/performance-factsheet/)는 목표·피드백·학습/개발을 연결하는 지속적인 성과 관리 활동을 설명한다. EMP3는 연말 단일 점수만 저장하지 않고 목표·중간 점검·근거·피드백을 보존하도록 제안한다. 이는 국내 법률 자문이나 평가 타당성 검증이 아니다.

## 자체 요구·추론과 한계

평활화 수학,20영역 항목 사전, 금액 가치 귀속, 과거 조직도, 다중 모델 재계산, DEFAULT/EXCLUDE/REQUIRED, AI 도구 접근 통제는 사용자 요구와 Codex 설계 후보다. Odoo가 동일 계산/데이터 구조를 제공한다고 주장하지 않는다. 직원별 순위·성과 인과성·모델 예측 정확도는 이 문서 조사로 입증되지 않는다.

문서의 업무 관계·화면 흐름만 요약했다. Odoo 코드·화면 자산·설문 원문을 복제하지 않았고 설치/배포도 하지 않았다. 향후 실제 코드/패키지 도입 시 해당 버전·배포 형태의 라이선스를 별도 확인한다. ERPNext 추가 비교는 이번 핵심 요구 충족에 필요하지 않아 미실시다.

9-1 완료 조건: 위13영역 공식 근거·자체 확장 구분, 실제 기존 구조와의 차이 [EMP3_DESIGN](EMP3_DESIGN.md) 기록. 문서 조사 PASS, Odoo 실제 제품 실행 NOT TESTED.

## 9-15 보고 화면 참고 갱신 (2026-12-06)

Odoo19.0 공식 [Appraisal analysis](https://www.odoo.com/documentation/19.0/vi/applications/hr/appraisals/reporting.html)의 부서·평가 등급별 막대 보고와 [그룹/검색](https://www.odoo.com/documentation/19.0/applications/general/search.html)의 다중 그룹 구분을 확인했다(공식 검색 본문, 기존 영문 appraisal_analysis 직접 열기 실패). EMP3의 동일 기간·모델 버전별 분리,임시값/원천 비중·정밀 Decimal·경제 귀속·권한 범위는 자체 확장이다. 코드/자산을 복제하지 않았다. Odoo 제품 실행은 NOT TESTED.
