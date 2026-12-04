
import React, { useState, useEffect } from 'react';
import { getAllDepts, getDeptById, createDept, updateDept, deleteDept, checkDeptNumber } from '../api/deptApi.js';
import { Modal, Button, Form, Table } from 'react-bootstrap';
import 'bootstrap/dist/css/bootstrap.min.css';

/*
 * Dept 컴포넌트
 *
 * Spring Boot의 REST API와 통신하여
 * 부서 전체 조회, 개별 조회, 등록, 수정, 삭제를 처리한다.
 *
 * React 주소: http://localhost:5173
 * Spring Boot 주소: http://localhost:8088
 *
 * Vite 프록시가 /api 요청을 Spring Boot로 전달한다.
 */



// 입력 폼의 초기값
const EMPTY_FORM = {
    deptno: '',
    dname: '',
    loc: ''
};

const Dept = ({ access = {}, authChecking = false } = {}) => {

    // 화면에 표시할 부서 목록
    const [rows, setRows] = useState([]);

    // 모달 창 표시 여부
    const [show, setShow] = useState(false);

    // 현재 작업: list, select, insert, update, delete
    const [mode, setMode] = useState('list');

    // 부서번호, 부서명, 지역 입력값
    const [form, setForm] = useState({ ...EMPTY_FORM });

    // 입력값 오류 메시지
    const [errors, setErrors] = useState({});

    // 서버 요청 진행 여부 (중복 클릭 방지)
    const [loading, setLoading] = useState(false);
    const [duplicate, setDuplicate] = useState({ value: null, checking: false });
    const [checkRequest] = useState({ version: 0 });
    const [serverError, setServerError] = useState('');
    const [selectedId, setSelectedId] = useState(false);

    /*
     * 입력값 검사 규칙
     *
     * deptno: 1~99 사이의 정수
     * dname : 필수, 최대 14바이트
     * loc   : 필수, 최대 13바이트
     *
     * 실제 DB 컬럼의 문자/바이트 길이 제한은
     * 서버에서도 별도로 검증해야 한다.
     */
    const RULE = {
        deptno: {
            re: /^(?:[1-9]|[1-9]\d)$/,
            msg: '부서 번호는 1~99 사이의 정수여야 합니다.'
        },
        dname: {
            min: 1,
            max: 14,
            msg: '부서 이름은 1~14바이트여야 합니다.'
        },
        loc: {
            min: 1,
            max: 13,
            msg: '부서 지역은 1~13바이트여야 합니다.'
        }
    };

    /*
     * 컴포넌트가 처음 화면에 나타나면
     * 부서 전체 목록을 불러온다.
     *
     * 개발 환경의 StrictMode에서는
     * useEffect가 추가 실행될 수 있다.
     */
    useEffect(() => {
        loadAll();
    }, [access.read]);

    /*
     * 전체 부서 목록 조회
     *
     * GET /api/dept/selectAll
     */
    const loadAll = async () => {
        if (!access.read) return;
        try {
            const res = await getAllDepts();

            // 응답 데이터가 배열인지 확인
            setRows(Array.isArray(res.data) ? res.data : []);

            console.log('[SELECT ALL]', res.data);

        } catch (error) {
            console.error('[SELECT ALL ERROR]', error);
            alert('부서 목록을 불러오지 못했습니다.');
        }
    };

    /*
     * 상단 버튼을 눌렀을 때 실행
     *
     * list   : 목록 새로고침
     * select : 상세 조회 모달
     * insert : 등록 모달
     * update : 수정 모달
     * delete : 삭제 모달
     */
    const open = (nextMode) => {
        if (!access[{ list: 'read', select: 'read', insert: 'create', update: 'update', delete: 'delete' }[nextMode]]) return;
        setSelectedId(false);
        checkRequest.version++;
        setDuplicate({ value: null, checking: false });
        setServerError('');

        setMode(nextMode);
        setForm({ ...EMPTY_FORM });
        setErrors({});

        if (nextMode === 'list') {
            setShow(false);
            loadAll();
        } else {
            setShow(true);
        }
    };

    /*
     * 모달 창 닫기
     */
    const close = () => {
        checkRequest.version++;
        setDuplicate({ value: null, checking: false });
        setShow(false);
        setForm({ ...EMPTY_FORM });
        setErrors({});
    };

    /*
     * 입력값이 변경되면 form 상태를 갱신한다.
     */
    const onChange = (event) => {

        const { name, value } = event.target;
        if (name === 'deptno') {
            checkRequest.version++;
            setDuplicate({ value: null, checking: false });
        }
        setServerError('');

        setForm(prev => ({
            ...prev,
            [name]: value
        }));

        // 해당 입력칸의 기존 오류 메시지 제거
        setErrors(prev => ({
            ...prev,
            [name]: fieldError(name, value, false) || undefined
        }));
    };

    const fieldError = (name, value, required = true) => {
        const text = String(value ?? '').trim();
        if (name === 'deptno') return RULE.deptno.re.test(text) ? '' : RULE.deptno.msg;
        if (mode !== 'insert' && mode !== 'update') return '';
        if (!text) return required ? '필수 입력 항목입니다.' : '';
        return inLen(value, RULE[name].min, RULE[name].max) ? '' : RULE[name].msg;
    };

    const checkNumber = async () => {
        if (!access.read || mode !== 'insert' || fieldError('deptno', form.deptno)) return false;
        const value = String(Number(form.deptno.trim()));
        const version = ++checkRequest.version;
        setDuplicate({ value: null, checking: true });
        try {
            const response = await checkDeptNumber(Number(value));
            if (version !== checkRequest.version) return false;
            if (typeof response.data.exists !== 'boolean') throw new Error('잘못된 중복 확인 응답');
            const exists = response.data.exists;
            setDuplicate({ value: exists ? null : value, checking: false });
            setErrors(prev => ({ ...prev, deptno: exists ? '이미 등록된 부서 번호입니다.' : undefined }));
            return !exists;
        } catch {
            if (version === checkRequest.version) {
                setDuplicate({ value: null, checking: false });
                setErrors(prev => ({ ...prev, deptno: '중복 확인에 실패했습니다. 다시 확인하세요.' }));
            }
            return false;
        }
    };

    const onBlur = (event) => {
        const { name, value } = event.target;
        if (!RULE[name]) return;
        setErrors(prev => ({ ...prev, [name]: fieldError(name, value) || undefined }));
        if (name === 'deptno' && mode === 'insert') checkNumber();
    };

    /*
     * Enter 키로 의도하지 않은 폼 제출 방지
     */
    const preventEnter = (event) => {
        if (event.key === 'Enter') {
            event.preventDefault();
        }
    };

    /*
     * 문자열 길이 검사
     */
    const inLen = (value, min, max) => {

        const length = new TextEncoder().encode(String(value ?? '').trim()).length;

        return length >= min && length <= max;
    };

    /*
     * 입력값 유효성 검사
     *
     * 조회와 삭제: 부서번호만 검사
     * 등록과 수정: 부서번호, 부서명, 지역 검사
     */
    const validate = () => {

        const nextErrors = {};

        const deptno = String(form.deptno ?? '').trim();
        const dname = String(form.dname ?? '').trim();
        const loc = String(form.loc ?? '').trim();

        if (!RULE.deptno.re.test(deptno)) {
            nextErrors.deptno = RULE.deptno.msg;
        }

        if (mode === 'insert' || mode === 'update') {

            if (!inLen(dname, RULE.dname.min, RULE.dname.max)) {
                nextErrors.dname = RULE.dname.msg;
            }

            if (!inLen(loc, RULE.loc.min, RULE.loc.max)) {
                nextErrors.loc = RULE.loc.msg;
            }
        }

        setErrors(nextErrors);

        return Object.keys(nextErrors).length === 0;
    };

    /*
     * 테이블 행을 클릭하면
     * 해당 부서 정보를 수정 모달에 채운다.
     */
    const fillFromRow = (dept) => {
        if (!access.update) return;
        setSelectedId(true);

        setForm({
            deptno: String(dept.deptno ?? ''),
            dname: dept.dname ?? '',
            loc: dept.loc ?? ''
        });

        setMode('update');
        setErrors({});
        setShow(true);
    };

    /*
     * 조회, 등록, 수정, 삭제 실행
     */
    const submit = async () => {
        if (!access[{ select: 'read', insert: 'create', update: 'update', delete: 'delete' }[mode]]) return;

        // 요청 중에는 중복 실행하지 않는다.
        if (loading || duplicate.checking) return;

        if (!validate()) {
            alert('입력값을 확인하세요.');
            return;
        }
        if (mode === 'insert' && access.read && duplicate.value !== String(Number(form.deptno.trim())) && !(await checkNumber())) return;

        const deptno = Number(form.deptno.trim());

        const payload = {
            dname: String(form.dname).trim(),
            loc: String(form.loc).trim()
        };

        setLoading(true);

        try {

            /*
             * 1. 부서 등록
             *
             * POST /api/dept/insert
             */
            if (mode === 'insert') {

                const res = await createDept({
                    deptno,
                    ...payload
                });

                console.log('[INSERT]', res.status, res.data);

                alert('부서를 등록하였습니다.');

                close();
                await loadAll();
                return;
            }

            /*
             * 2. 부서 수정
             *
             * PUT /api/dept/update/{deptno}
             */
            if (mode === 'update') {

                const res = await updateDept(deptno, payload);

                console.log('[UPDATE]', res.status, res.data);

                alert('부서를 수정하였습니다.');

                close();
                await loadAll();
                return;
            }

            /*
             * 3. 부서 삭제
             *
             * DELETE /api/dept/delete/{deptno}
             */
            if (mode === 'delete') {

                // 삭제 전에 존재 여부를 확인한다.
                if (access.read) await getDeptById(deptno);

                const confirmed = window.confirm(
                    `${deptno}번 부서를 삭제하시겠습니까?`
                );

                if (!confirmed) return;

                const res = await deleteDept(deptno);

                console.log('[DELETE]', res.status);

                alert('부서를 삭제하였습니다.');

                close();
                await loadAll();
                return;
            }

            /*
             * 4. 부서 개별 조회
             *
             * GET /api/dept/select/{deptno}
             */
            if (mode === 'select') {

                const res = await getDeptById(deptno);

                console.log('[SELECT ONE]', res.data);

                setRows([res.data]);

                alert('부서 정보를 조회하였습니다.');

                close();
                return;
            }

        } catch (error) {
            setServerError(typeof error?.response?.data === 'string' ? error.response.data : '작업을 완료하지 못했습니다.');

            console.error('[API ERROR]', error);

            const status = error?.response?.status;

            if (status === 404) {

                setErrors(prev => ({
                    ...prev,
                    deptno: '해당 부서 번호가 없습니다.'
                }));

                alert('해당 부서 번호가 없습니다.');
                return;
            }

            if (status === 409) {
                alert(error?.response?.data || '중복 부서번호 또는 소속 사원 제약조건을 확인하세요.');
                return;
            }

            const serverMessage = error?.response?.data;

            const message =
                typeof serverMessage === 'string' && serverMessage
                    ? serverMessage
                    : error.message || '작업을 완료할 수 없습니다.';

            alert(message);

        } finally {

            // 성공, 실패, 취소 여부와 관계없이 요청 상태 초기화
            setLoading(false);
        }
    };

    /*
     * 현재 작업에 따라 버튼 이름을 결정한다.
     */
    const actionLabel =
        mode === 'insert' ? '입력' :
            mode === 'update' ? '수정' :
                mode === 'delete' ? '삭제' :
                    mode === 'list' ? '목록' : '조회';

    // 등록과 수정 모드에서만 이름과 지역을 표시
    const isEdit = mode === 'insert' || mode === 'update';

    return (
        <div className="container p-3 my-3 border">

            <h3 className="text-center mb-3">
                React 부서 관리
            </h3>
            {serverError && <p role="alert" className="text-danger">{serverError}</p>}

            {/* 상단 기능 버튼 */}
            <div className="d-flex justify-content-center flex-wrap gap-2 mb-3">

                {access.read && <><Button
                    variant="outline-secondary"
                    onClick={() => open('list')}
                >
                    부서 목록
                </Button>

                <Button
                    variant="outline-secondary"
                    onClick={() => open('select')}
                >
                    부서 상세 보기
                </Button>
                </>}

                {access.create && <Button
                    variant="outline-secondary"
                    onClick={() => open('insert')}
                >
                    부서 입력
                </Button>}

                {access.update && <Button
                    variant="outline-secondary"
                    onClick={() => open('update')}
                >
                    부서 수정
                </Button>}

                {access.delete && <Button
                    variant="outline-secondary"
                    onClick={() => open('delete')}
                >
                    부서 삭제
                </Button>}

            </div>

            {/* 부서 목록 테이블 */}
            {access.read && <div className="table-responsive">

                <Table striped bordered hover className="align-middle">

                    <thead>
                    <tr>
                        <th>부서 번호</th>
                        <th>부서 이름</th>
                        <th>부서 지역</th>
                    </tr>
                    </thead>

                    <tbody>

                    {rows.length === 0 && (
                        <tr>
                            <td colSpan={3} className="text-center">
                                조회한 데이터가 없습니다.
                            </td>
                        </tr>
                    )}

                    {rows.map((dept) => (
                        <tr
                            key={dept.deptno}
                            role={access.update ? 'button' : undefined}
                            onClick={access.update ? () => fillFromRow(dept) : undefined}
                        >
                            <td>{dept.deptno}</td>
                            <td>{dept.dname}</td>
                            <td>{dept.loc}</td>
                        </tr>
                    ))}

                    </tbody>

                </Table>

            </div>}

            {/* 등록, 조회, 수정, 삭제 모달 */}
            <Modal show={show && !authChecking} onHide={close}>

                <Modal.Header closeButton>
                    <Modal.Title>
                        부서 {actionLabel}
                    </Modal.Title>
                </Modal.Header>

                <Modal.Body>
                    {serverError && <p role="alert" className="text-danger">{serverError}</p>}

                    <Form
                        onKeyDown={preventEnter}
                        onSubmit={(event) => event.preventDefault()}
                        noValidate
                        onBlur={onBlur}
                    >

                        {/* 부서 번호 */}
                        <Form.Group className="mb-2">

                            <Form.Label>부서 번호</Form.Label>

                            <Form.Control
                                type="text"
                                name="deptno"
                                value={form.deptno}
                                onChange={onChange}
                                isInvalid={!!errors.deptno}
                                placeholder="예) 40"
                                readOnly={mode === 'update' && selectedId}
                            />

                            <Form.Control.Feedback type="invalid">
                                {errors.deptno}
                            </Form.Control.Feedback>

                        </Form.Group>

                        {/* 등록 및 수정일 때만 표시 */}
                        {isEdit && (
                            <>
                                <Form.Group className="mb-2">

                                    <Form.Label>부서 이름</Form.Label>

                                    <Form.Control
                                        type="text"
                                        name="dname"
                                        value={form.dname}
                                        onChange={onChange}
                                        isInvalid={!!errors.dname}
                                        placeholder="부서 이름 입력"
                                    />

                                    <Form.Control.Feedback type="invalid">
                                        {errors.dname}
                                    </Form.Control.Feedback>

                                </Form.Group>

                                <Form.Group className="mb-3">

                                    <Form.Label>부서 지역</Form.Label>

                                    <Form.Control
                                        type="text"
                                        name="loc"
                                        value={form.loc}
                                        onChange={onChange}
                                        isInvalid={!!errors.loc}
                                        placeholder="부서 지역 입력"
                                    />

                                    <Form.Control.Feedback type="invalid">
                                        {errors.loc}
                                    </Form.Control.Feedback>

                                </Form.Group>
                            </>
                        )}

                        {/* 모달 실행 버튼 */}
                        <div className="d-flex gap-2">

                            <Button
                                variant="outline-info"
                                onClick={submit}
                                disabled={loading || duplicate.checking}
                            >
                                {loading ? '처리 중...' : duplicate.checking ? '중복 확인 중...' : actionLabel}
                            </Button>

                            <Button
                                variant="outline-secondary"
                                onClick={close}
                                disabled={loading}
                            >
                                닫기
                            </Button>

                        </div>

                    </Form>

                </Modal.Body>

            </Modal>

        </div>
    );
};

export default Dept;
