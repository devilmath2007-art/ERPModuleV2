import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.security.MessageDigest;

/** Explicit, operator-invoked migration. Never prints credentials or row contents. */
class AuditSchema {
    static final Path BASELINE = Path.of(".runtime/audit-db-before.properties");
    static final String[] OLD = {"DEPT","EMP","EMP2","ACCOUNT","PERMISSIONS","ACCOUNT_PERMISSION"};
    static final String[] NEW = {"ERP_AUDIT_LOG","ERP_AUDIT_LOG_SEQ","ERP_AUDIT_LOG_PK","ERP_AUDIT_LOG_UK","ERP_AUDIT_RESULT_CK","ERP_AUDIT_TIME_IDX"};
    static Properties fingerprint(Connection c) throws Exception {
        Properties p = new Properties();
        for (String table : OLD) {
            var rows = new ArrayList<String>();
            try (var s=c.createStatement(); var r=s.executeQuery("SELECT * FROM "+table)) {
                int n=r.getMetaData().getColumnCount();
                while(r.next()) {var b=new StringBuilder();for(int i=1;i<=n;i++){String v=r.getString(i);b.append(v==null?"-1:":v.length()+":"+v).append('|');}rows.add(b.toString());}
            }
            Collections.sort(rows);var digest=MessageDigest.getInstance("SHA-256");for(String row:rows)digest.update(row.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            p.setProperty(table,rows.size()+":"+HexFormat.of().formatHex(digest.digest()));
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT TABLE_NAME,COLUMN_NAME,DATA_TYPE,DATA_LENGTH,NULLABLE FROM USER_TAB_COLUMNS WHERE TABLE_NAME NOT LIKE 'ERP_AUDIT%' ORDER BY TABLE_NAME,COLUMN_ID")) {
            var d=MessageDigest.getInstance("SHA-256");while(r.next())for(int i=1;i<=5;i++)d.update((r.getString(i)+"|").getBytes(java.nio.charset.StandardCharsets.UTF_8));p.setProperty("old-columns",HexFormat.of().formatHex(d.digest()));
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT SEQUENCE_NAME,LAST_NUMBER,INCREMENT_BY FROM USER_SEQUENCES WHERE SEQUENCE_NAME <> 'ERP_AUDIT_LOG_SEQ' ORDER BY SEQUENCE_NAME")) {
            while(r.next())p.setProperty("sequence."+r.getString(1),r.getString(2)+":"+r.getString(3));
        }
        return p;
    }
    public static void main(String[] args) {
        int applied=0;
        try(var c=DriverManager.getConnection(System.getenv("DB_URL"),System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD"))) {
            try(var s=c.createStatement();var r=s.executeQuery("SELECT USER,SYS_CONTEXT('USERENV','SERVICE_NAME') FROM DUAL")){r.next();if(!r.getString(1).equals("SCOTT")||!r.getString(2).toLowerCase().contains("freepdb1"))throw new IllegalStateException("Unexpected schema/service");}
            String mode=args.length==0?"check":args[0];
            if(mode.equals("check")) {
                for(String name:NEW)try(var s=c.prepareStatement("SELECT COUNT(*) FROM USER_OBJECTS WHERE OBJECT_NAME=? UNION ALL SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE CONSTRAINT_NAME=?")){s.setString(1,name);s.setString(2,name);try(var r=s.executeQuery()){while(r.next())if(r.getInt(1)>0)throw new IllegalStateException("New object name collision");}}
                if(Files.exists(BASELINE))throw new IllegalStateException("Baseline already exists; preserve and inspect it");
                var p=fingerprint(c);try(var out=Files.newOutputStream(BASELINE)){p.store(out,"Existing objects only: no row values");}
                System.out.println("PASS SCOTT/FREEPDB1, new names available; existing data/schema/sequence fingerprints recorded");
            } else if(mode.equals("apply")) {
                if(!Files.exists(BASELINE))throw new IllegalStateException("Preflight baseline required");
                // Repeat all collision checks immediately before DDL. No IF NOT EXISTS or overwrites.
                for(String name:NEW)try(var s=c.prepareStatement("SELECT COUNT(*) FROM USER_OBJECTS WHERE OBJECT_NAME=? UNION ALL SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE CONSTRAINT_NAME=?")){s.setString(1,name);s.setString(2,name);try(var r=s.executeQuery()){while(r.next())if(r.getInt(1)>0)throw new IllegalStateException("New object name collision");}}
                String sql=Files.readString(Path.of("db/migrations/006_audit_log.sql")).replaceAll("(?m)--.*$","");
                for(String command:sql.split(";"))if(!command.isBlank()){try(var s=c.createStatement()){s.execute(command.trim());applied++;}}
                System.out.println("PASS Applied "+applied+" statements: only new audit sequence/table/index");
            } else if(mode.equals("verify")) {
                var before=new Properties();try(var in=Files.newInputStream(BASELINE)){before.load(in);}var after=fingerprint(c);
                if(!before.equals(after))throw new IllegalStateException("Existing object fingerprint changed; investigate without modifying it");
                System.out.println("PASS Existing six tables, schema columns and existing sequences unchanged");
            } else throw new IllegalArgumentException("Unknown operation");
        } catch(Exception e) {System.out.println("FAIL Audit schema operation; applied="+applied+"; type="+e.getClass().getSimpleName()+ (e instanceof SQLException s?"; SQL code="+s.getErrorCode():""));System.exit(1);}
    }
}
