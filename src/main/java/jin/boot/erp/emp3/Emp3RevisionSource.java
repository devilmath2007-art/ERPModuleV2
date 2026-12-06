package jin.boot.erp.emp3;
import java.util.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.stereotype.Component;
/** Hashes only current access metadata, never HR values; used only for already-watching sessions. */
@Component
public class Emp3RevisionSource {
 private final JdbcTemplate db;
 public Emp3RevisionSource(JdbcTemplate db){this.db=db;}
 public String snapshot(String username,String dataset){
  var accounts=db.queryForList("SELECT ID FROM ACCOUNT WHERE USERNAME=? AND ENABLED=1 AND REGISTRATION_PENDING=0",username);if(accounts.size()!=1)return null;Object actor=accounts.getFirst().get("ID");
  var grants=db.queryForList("SELECT ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO FROM E3_ACCESS_GRANT WHERE DATASET_ID=? AND ACTOR_ACCOUNT_ID=? AND VALID_FROM<=TRUNC(SYSDATE) AND (VALID_TO IS NULL OR VALID_TO>TRUNC(SYSDATE)) ORDER BY ID",dataset,actor);if(grants.isEmpty())return null;
  var maps=db.queryForList("SELECT ID,EMPLOYEE_ID FROM E3_SOURCE_MAP WHERE DATASET_ID=? AND SOURCE_MODULE='ACCOUNT' AND SOURCE_KEY=? ORDER BY ID",dataset,actor.toString());
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((grants.toString()+maps.toString()).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA256 unavailable");}
 }
}
