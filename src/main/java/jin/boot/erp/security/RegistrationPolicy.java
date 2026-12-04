package jin.boot.erp.security;

import java.util.LinkedHashMap;
import java.util.Map;

public final class RegistrationPolicy {
    private RegistrationPolicy() {}
    public static Map<String, String> validate(String username, String password, String confirmation) {
        var errors = new LinkedHashMap<String, String>();
        if (username == null || !username.matches("[A-Za-z0-9_.-]{1,50}"))
            errors.put("username", "아이디는 영문, 숫자, 밑줄, 점, 하이픈으로 1~50자 입력하세요.");
        String reason = null;
        if (password == null || password.length() < 10 || password.length() > 64) reason = "비밀번호는 10~64자로 입력하세요.";
        else if (!password.matches("[!-~]+")) reason = "비밀번호에는 공백 없이 영문, 숫자, ASCII 특수문자만 사용하세요.";
        else if (!password.matches(".*[A-Z].*")) reason = "영문 대문자를 1개 이상 포함하세요.";
        else if (!password.matches(".*[a-z].*")) reason = "영문 소문자를 1개 이상 포함하세요.";
        else if (!password.matches(".*[0-9].*")) reason = "숫자를 1개 이상 포함하세요.";
        else if (password.chars().allMatch(c -> Character.isLetterOrDigit(c))) reason = "특수문자를 1개 이상 포함하세요.";
        else if (password.equals(username)) reason = "비밀번호는 아이디와 다르게 입력하세요.";
        if (reason != null) errors.put("password", reason);
        if (confirmation == null || !confirmation.equals(password)) errors.put("confirmation", "비밀번호 확인이 일치하지 않습니다.");
        return errors;
    }
    public static boolean validUsername(String username) { return username != null && username.matches("[A-Za-z0-9_.-]{1,50}"); }
}
