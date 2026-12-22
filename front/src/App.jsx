
import React, { useState, useEffect } from 'react';
import { watchCurrentUser } from './api/authState.js';
import { syncPermissionNavigation } from './permissionNavigation.js';
import AccountPermissions from './admin/AccountPermissions.jsx';
import { domainAccess } from './authorization.js';
import './App.css';

// 부서관리 컴포넌트를 가져온다.
import Dept from './dept/Dept.jsx';
import Emp from './emp/Emp.jsx';
import Emp2 from './emp2/Emp2.jsx';
import Emp3 from './emp3/Emp3.jsx';
import EmpCountChatbot from './emp3/EmpCountChatbot.jsx';

/*
 * App 컴포넌트
 *
 * React 애플리케이션의 메인 화면이다.
 *
 * Dept 컴포넌트를 불러와
 * 부서 조회, 등록, 수정, 삭제 화면을 표시한다.
 */
function App() {
    const page = document.getElementById('root')?.dataset.page || new URLSearchParams(window.location.search).get('page') || 'dept';
    const [user, setUser] = useState(null);
    const [authError, setAuthError] = useState(false);
    const [checking, setChecking] = useState(false);
    const [chatbotChecking, setChatbotChecking] = useState(true);
    useEffect(() => watchCurrentUser({
        preserveVerified: page === 'emp3' || page === 'chatbot',
        onChatbotChecking: () => setChatbotChecking(true),
        onChecking: () => { setChecking(true); setAuthError(false); },
        onUser: next => { setUser(next); setChecking(false); setChatbotChecking(false); syncPermissionNavigation(next); },
        onError: error => {
            setUser(null); setChecking(false); setAuthError(true);
            syncPermissionNavigation({role: '', permissions: []});
            if (error?.response?.status === 401) window.location.assign('/login');
        },
    }), []);
    if (authError) return <p role="alert">로그인 정보를 확인하지 못했습니다. 새로고침하거나 다시 로그인하세요.</p>;
    if (!user) return <p role="status">로그인 정보 확인 중...</p>;
    if (page === 'chatbot') {
        const allowed =
            ['DEVELOPER', 'OPERATOR'].includes(user.role) &&
            user.chatbotAllowed === true;

        if (!allowed) {
            return <p role="alert">
                {chatbotChecking
                    ? '챗봇 사용 권한 확인 중...'
                    : '챗봇 사용 권한이 없습니다. 관리자에게 권한을 확인하세요.'}
            </p>;
        }

        const params = new URLSearchParams(window.location.search);
        const dataset = params.get('dataset') || 'SYN-full-009a46312bca';
        const asOf = params.get('asOf') || '2025-12-31';

        return <EmpCountChatbot
            key={`${user.username}-${user.role}-${user.chatbotRevision}-${dataset}-${asOf}`}
            dataset={dataset}
            asOf={asOf}
            standalone
            authChecking={checking || chatbotChecking}
        />;
    }
    if (page === 'emp3') return <Emp3 key={user.username} authChecking={checking} chatbotAllowed={!chatbotChecking && ['DEVELOPER','OPERATOR'].includes(user.role) && user.chatbotAllowed === true} chatbotRevision={user.chatbotRevision}/>;
    const access = domainAccess(user, page.toUpperCase());
    if (page === 'admin') return user.role === 'DEVELOPER' ? <div hidden={checking}><AccountPermissions key={user.username} /></div> : <p role="alert">이 화면에 접근할 권한이 없습니다.</p>;
    if (!access.visible) return <p role="alert">이 화면에 접근할 권한이 없습니다. <a href="/">메인 화면</a></p>;
    const screenKey = JSON.stringify([user.username, user.role, user.permissions, page]);

    return (
        <>{checking && <p role="status">로그인 정보 확인 중...</p>}
        <div className="App" hidden={checking}>

            {/* 부서관리 화면 표시 */}
            <p>로그인 사용자: {user.username} · ROLE: {user.role}</p>
            {page === 'emp' ? <Emp key={screenKey} access={access} authChecking={checking} canReadDepartments={domainAccess(user, 'DEPT').read} /> : page === 'emp2' ? <Emp2 key={screenKey} access={access} authChecking={checking} /> : <Dept key={screenKey} access={access} authChecking={checking} />}

        </div></>
    );
}

export default App;
