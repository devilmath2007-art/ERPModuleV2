package jin.boot.erp.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "ACCOUNT")
public class Account {

    // 계정을 구분하는 고유 번호
    // Oracle의 ACCOUNT_SEQ 시퀀스를 이용하여 자동 생성
    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "account_seq_gen"
    )
    @SequenceGenerator(
            name = "account_seq_gen",
            sequenceName = "ACCOUNT_SEQ",
            allocationSize = 1
    )
    private Long id;

    // 로그인할 때 사용하는 아이디
    // 같은 아이디는 중복해서 사용할 수 없음
    @Column(nullable = false, unique = true, length = 50)
    private String username;

    // 실제 비밀번호를 저장하지 않음
    // BCrypt로 변환된 비밀번호 해시값을 저장
    @Column(nullable = false, length = 100)
    private String password;

    // 사용자의 기본 역할
    // DEVELOPER : 개발자
    // OPERATOR  : 담당자
    // USER      : 일반 사용자
    @Column(nullable = false, length = 20)
    private String role;

    // 계정 사용 가능 여부
    // true  : 로그인 가능
    // false : 로그인 불가능
    //
    // 향후 회원가입 후 개발자가 사용을 승인하는 기능과 연결
    @Column(nullable = false)
    private boolean enabled;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}