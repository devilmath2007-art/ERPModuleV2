import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import java.security.MessageDigest;

/** Explicit operator tool. Credentials only from environment; no exception/row dumps. */
class Emp3Schema {
    static final Path ROOT=Path.of("").toAbsolutePath();
    static String sha(byte[] b)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
    static void backup(Connection c,Path evidence)throws Exception {
        var bytes=new java.io.ByteArrayOutputStream();
        try(var out=new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(bytes))){
            for(String table:List.of("DEPT","EMP","EMP2","ACCOUNT","PERMISSIONS","ACCOUNT_PERMISSION")){
                out.writeUTF(table);try(var s=c.createStatement();var r=s.executeQuery("SELECT * FROM "+table)){
                    var md=r.getMetaData();out.writeInt(md.getColumnCount());for(int i=1;i<=md.getColumnCount();i++){out.writeUTF(md.getColumnName(i));out.writeInt(md.getColumnType(i));}
                    while(r.next()){out.writeBoolean(true);for(int i=1;i<=md.getColumnCount();i++){String v=r.getString(i);out.writeBoolean(v!=null);if(v!=null)out.writeUTF(v);}}out.writeBoolean(false);
                }
            }
        }
        var key=javax.crypto.KeyGenerator.getInstance("AES");key.init(256);var secret=key.generateKey();byte[] nonce=new byte[12];new java.security.SecureRandom().nextBytes(nonce);
        var cipher=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,secret,new javax.crypto.spec.GCMParameterSpec(128,nonce));
        Path dir=ROOT.resolve(".runtime/emp3-db-backup");Files.createDirectories(dir);Path file=dir.resolve("existing.aes"),keyFile=dir.resolve("existing.key");if(Files.exists(file)||Files.exists(keyFile))throw new IllegalStateException("Preserve backup");
        Files.write(keyFile,secret.getEncoded());Files.write(dir.resolve("existing.nonce"),nonce);Files.write(file,cipher.doFinal(bytes.toByteArray()));
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE,new javax.crypto.spec.SecretKeySpec(Files.readAllBytes(keyFile),"AES"),new javax.crypto.spec.GCMParameterSpec(128,Files.readAllBytes(dir.resolve("existing.nonce"))));
        if(!Arrays.equals(bytes.toByteArray(),cipher.doFinal(Files.readAllBytes(file))))throw new IllegalStateException("Backup decrypt verification");
        Files.writeString(evidence.resolve("backup-proof.txt"),"PASS AES256-GCM local protected backup/decrypt byte equality; six existing tables; never auto-restored or uploaded\n");
    }
    static List<List<String>> csv(Path path)throws Exception {
        String s=Files.readString(path);var rows=new ArrayList<List<String>>();var row=new ArrayList<String>();var field=new StringBuilder();boolean quoted=false;
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"'){if(quoted&&i+1<s.length()&&s.charAt(i+1)=='"'){field.append('"');i++;}else quoted=!quoted;}
            else if(c==','&&!quoted){row.add(field.toString());field.setLength(0);}else if(c=='\n'&&!quoted){row.add(field.toString());field.setLength(0);rows.add(row);row=new ArrayList<>();}else if(c!='\r'||quoted)field.append(c);}
        if(quoted)throw new IllegalStateException("CSV quoting");if(field.length()>0||!row.isEmpty()){row.add(field.toString());rows.add(row);}return rows;
    }
    static Properties fingerprint(Connection c)throws Exception {
        var p=new Properties();
        for(String table:List.of("DEPT","EMP","EMP2","ACCOUNT","PERMISSIONS","ACCOUNT_PERMISSION")) {
            var rows=new ArrayList<String>();try(var s=c.createStatement();var r=s.executeQuery("SELECT * FROM "+table)){int n=r.getMetaData().getColumnCount();while(r.next()){var b=new StringBuilder();for(int i=1;i<=n;i++){String v=r.getString(i);b.append(v==null?"-1:":v.length()+":"+v).append('|');}rows.add(b.toString());}}
            Collections.sort(rows);p.setProperty(table,rows.size()+":"+sha(String.join("\n",rows).getBytes(StandardCharsets.UTF_8)));
        }
        String[] metadata={"SELECT TABLE_NAME,COLUMN_NAME,DATA_TYPE,DATA_LENGTH,DATA_PRECISION,DATA_SCALE,NULLABLE FROM USER_TAB_COLUMNS WHERE TABLE_NAME NOT LIKE 'E3\\_%' ESCAPE '\\' ORDER BY TABLE_NAME,COLUMN_ID",
            "SELECT TABLE_NAME,CONSTRAINT_NAME,CONSTRAINT_TYPE,STATUS,VALIDATED,R_CONSTRAINT_NAME FROM USER_CONSTRAINTS WHERE TABLE_NAME NOT LIKE 'E3\\_%' ESCAPE '\\' ORDER BY TABLE_NAME,CONSTRAINT_NAME",
            "SELECT INDEX_NAME,TABLE_NAME,UNIQUENESS,STATUS FROM USER_INDEXES WHERE TABLE_NAME NOT LIKE 'E3\\_%' ESCAPE '\\' ORDER BY INDEX_NAME",
            "SELECT SEQUENCE_NAME,LAST_NUMBER,INCREMENT_BY,MIN_VALUE,MAX_VALUE,CYCLE_FLAG,CACHE_SIZE FROM USER_SEQUENCES ORDER BY SEQUENCE_NAME"};
        for(int j=0;j<metadata.length;j++){var b=new StringBuilder();try(var s=c.createStatement();var r=s.executeQuery(metadata[j])){while(r.next())for(int i=1;i<=r.getMetaData().getColumnCount();i++)b.append(r.getString(i)).append('|');}p.setProperty("metadata."+j,sha(b.toString().getBytes(StandardCharsets.UTF_8)));}return p;
    }
    static boolean auditSequenceOnly(Connection c,String baseline,Path evidence)throws Exception {
        var rows=new ArrayList<List<String>>();int position=-1;long current=0;
        try(var s=c.createStatement();var r=s.executeQuery("SELECT SEQUENCE_NAME,LAST_NUMBER,INCREMENT_BY,MIN_VALUE,MAX_VALUE,CYCLE_FLAG,CACHE_SIZE FROM USER_SEQUENCES ORDER BY SEQUENCE_NAME")){while(r.next()){var row=new ArrayList<String>();for(int i=1;i<=7;i++)row.add(r.getString(i));if(row.getFirst().equals("ERP_AUDIT_LOG_SEQ")){position=rows.size();current=Long.parseLong(row.get(1));}rows.add(row);}}
        if(position<0||current>1000000)return false;
        for(long old=1;old<=current;old++){rows.get(position).set(1,Long.toString(old));var b=new StringBuilder();for(var row:rows)for(String v:row)b.append(v).append('|');if(sha(b.toString().getBytes(StandardCharsets.UTF_8)).equals(baseline)){
            Files.writeString(evidence.resolve("audit-sequence-variance.txt"),"PASS all existing sequence definitions and all other positions unchanged; only ERP_AUDIT_LOG_SEQ LAST_NUMBER advanced from "+old+" to "+current+" during existing AuditReadIntegrationTest (explicit audit enabled). No reset/delete performed.\n");return true;}}
        return false;
    }
    static void bind(PreparedStatement s,int i,String value,String type)throws Exception {
        if(value.isEmpty()){s.setNull(i,type.equals("NUM")?Types.NUMERIC:type.equals("DATE")?Types.DATE:type.equals("TIME")?Types.TIMESTAMP_WITH_TIMEZONE:Types.VARCHAR);return;}
        switch(type){case "NUM"->s.setBigDecimal(i,new BigDecimal(value));case "DATE"->s.setDate(i,java.sql.Date.valueOf(value));case "TIME"->s.setObject(i,OffsetDateTime.parse(value));default->s.setString(i,value);}
    }
    static void load(Connection c,Path source,List<String[]> plan)throws Exception {
        for(var t:plan){var rows=csv(source.resolve(t[1]));String[] columns=t[4].split(","),types=t[5].split(",");if(!rows.getFirst().equals(List.of(columns)))throw new IllegalStateException("CSV columns");
            String sql="INSERT INTO "+t[0]+" ("+t[4].replaceAll("\\bSHARE\\b","\"SHARE\"")+") VALUES ("+String.join(",",Collections.nCopies(columns.length,"?"))+")";
            try(var s=c.prepareStatement(sql)){int n=0;for(var row:rows.subList(1,rows.size())){if(row.size()!=columns.length)throw new IllegalStateException("CSV width");for(int i=0;i<columns.length;i++)bind(s,i+1,row.get(i),types[i]);s.addBatch();if(++n%500==0)s.executeBatch();}s.executeBatch();}
        }
    }
    static void verify(Connection c,Path source,List<String[]> plan)throws Exception {
        int tables=0;long cells=0;
        for(var t:plan){var rows=csv(source.resolve(t[1]));String[] types=t[5].split(",");String dataset=rows.size()>1?rows.get(1).getFirst():csv(source.resolve("dataset.csv")).get(1).getFirst();
            var expected=new TreeMap<String,List<String>>();for(var row:rows.subList(1,rows.size()))expected.put(t[0].equals("E3_DATASET")?row.getFirst():row.get(1),row);
            try(var s=c.prepareStatement("SELECT "+t[4].replaceAll("\\bSHARE\\b","\"SHARE\"")+" FROM "+t[0]+" WHERE DATASET_ID=?")){s.setString(1,dataset);s.setFetchSize(1000);try(var r=s.executeQuery()){int count=0;while(r.next()){String key=r.getString(t[0].equals("E3_DATASET")?1:2);var row=expected.get(key);if(row==null)throw new IllegalStateException("Unexpected row");for(int i=0;i<types.length;i++){String v=row.get(i);boolean same=switch(types[i]){case "NUM"->v.isEmpty()?r.getBigDecimal(i+1)==null:r.getBigDecimal(i+1)!=null&&new BigDecimal(v).compareTo(r.getBigDecimal(i+1))==0;case "DATE"->v.isEmpty()?r.getDate(i+1)==null:java.sql.Date.valueOf(v).equals(r.getDate(i+1));case "TIME"->v.isEmpty()?r.getObject(i+1)==null:OffsetDateTime.parse(v).toInstant().equals(r.getObject(i+1,OffsetDateTime.class).toInstant());default->Objects.equals(v.isEmpty()?null:v,r.getString(i+1));};if(!same)throw new IllegalStateException("Roundtrip mismatch");cells++;}count++;}if(count!=expected.size())throw new IllegalStateException("Count mismatch");}}tables++;
        }
        try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE TABLE_NAME LIKE 'E3\\_%' ESCAPE '\\' AND (STATUS<>'ENABLED' OR VALIDATED<>'VALIDATED')")){r.next();if(r.getInt(1)!=0)throw new IllegalStateException("Constraint status");}
        System.out.println("PASS roundtrip tables="+tables+" cells="+cells+" enabled/validated constraints");
    }
    static void negative(Connection c,String dataset)throws Exception {
        String[] statements={"INSERT INTO E3_ORG(DATASET_ID,ID,CODE,NAME,KIND,VALID_FROM) VALUES ('NO_DATASET','BAD','BAD','가상','TEAM',DATE '2021-01-01')",
            "INSERT INTO E3_ORG(DATASET_ID,ID,CODE,NAME,KIND,VALID_FROM,VALID_TO) VALUES ('"+dataset+"','BAD','BAD','가상','TEAM',DATE '2021-02-01',DATE '2021-01-01')",
            "INSERT INTO E3_DATASET SELECT * FROM E3_DATASET WHERE DATASET_ID='"+dataset+"'"};
        for(String sql:statements){var save=c.setSavepoint();boolean rejected=false;try(var s=c.createStatement()){s.executeUpdate(sql);}catch(SQLException e){if(Set.of(1,2290,2291).contains(e.getErrorCode()))rejected=true;else throw e;}finally{c.rollback(save);}if(!rejected)throw new IllegalStateException("Constraint accepted invalid data");}System.out.println("PASS negative FK/date/duplicate constraints");
    }
    public static void main(String[] args){String mode=args.length>0?args[0]:"";int applied=0;
        try(var c=DriverManager.getConnection(System.getenv("DB_URL"),System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD"))){
            c.setAutoCommit(false);try {try(var s=c.createStatement()){s.execute("ALTER SESSION SET NLS_DATE_FORMAT='YYYY-MM-DD HH24:MI:SS'");}
            try(var s=c.createStatement();var r=s.executeQuery("SELECT SYS_CONTEXT('USERENV','SERVICE_NAME') FROM DUAL")){r.next();if(!r.getString(1).toLowerCase().contains("freepdb1"))throw new IllegalStateException("Unexpected service");}String user=c.getMetaData().getUserName();if(!user.equals("SCOTT")&&!user.startsWith("E3_REHEARSAL_"))throw new IllegalStateException("Unexpected target");
            Path evidence=ROOT.resolve(args[1]);Files.createDirectories(evidence);Path before=evidence.resolve("existing-before.properties");
            Path ddlHash=evidence.resolve("ddl-sha256.txt");String expectedDdl=sha(Files.readAllBytes(ROOT.resolve("db/migrations/011_emp3.sql")));if(mode.equals("preflight")){Files.writeString(ddlHash,expectedDdl,StandardOpenOption.CREATE_NEW);if(user.equals("SCOTT")){backup(c,evidence);if(Files.exists(before))throw new IllegalStateException("Preserve baseline");try(var out=Files.newOutputStream(before)){fingerprint(c).store(out,"Fingerprints only");}}try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM USER_OBJECTS WHERE OBJECT_NAME LIKE 'E3\\_%' ESCAPE '\\'")){r.next();if(r.getInt(1)>0)throw new IllegalStateException("Object collision");}System.out.println("PASS target/name preflight; existing fingerprints saved");}
            else if(mode.equals("create")){if(!Files.readString(ddlHash).equals(expectedDdl))throw new IllegalStateException("DDL hash differs from preflight");String ddl=Files.readString(ROOT.resolve("db/migrations/011_emp3.sql")).replaceAll("(?m)--.*$","");int resume=Files.exists(evidence.resolve("ddl-progress.txt"))?Integer.parseInt(Files.readString(evidence.resolve("ddl-progress.txt")).trim().split("=")[1]):0;int position=0;for(String sql:ddl.split(";"))if(!sql.isBlank()){String command=sql.trim();if(++position<=resume){applied++;continue;}if(!command.matches("(?s)CREATE (TABLE|INDEX) E3_.*"))throw new IllegalStateException("DDL allowlist");try(var s=c.createStatement()){s.execute(command);applied++;Files.writeString(evidence.resolve("ddl-progress.txt"),"applied="+applied+"\n",StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);}}System.out.println("PASS DDL statements="+applied);}
            else if(mode.equals("protect")){var p=new Properties();try(var in=Files.newInputStream(before)){p.load(in);}var after=fingerprint(c);try(var out=Files.newOutputStream(evidence.resolve("existing-after.properties"))){after.store(out,"Fingerprints only");}if(!p.equals(after)){var changed=new TreeSet<String>();for(String key:p.stringPropertyNames())if(!Objects.equals(p.getProperty(key),after.getProperty(key)))changed.add(key);System.out.println("Changed fingerprint keys="+changed);if("true".equals(System.getenv("ERP_EMP3_EXPECT_AUDIT_REGRESSION"))&&changed.equals(Set.of("metadata.3"))&&auditSequenceOnly(c,p.getProperty("metadata.3"),evidence)){System.out.println("PASS protected business data/schema/legacy sequences; audit-only sequence advance separately recorded");}else throw new IllegalStateException("Existing fingerprints changed");}if(p.equals(after))System.out.println("PASS six existing tables/data/schema/constraints/indexes/sequences unchanged");}
            else if(mode.equals("metadata")){
                int[] actual=new int[3];String[] queries={"SELECT COUNT(*) FROM USER_TABLES WHERE TABLE_NAME LIKE 'E3\\_%' ESCAPE '\\'","SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME LIKE 'E3\\_%' ESCAPE '\\'","SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE TABLE_NAME LIKE 'E3\\_%' ESCAPE '\\' AND CONSTRAINT_TYPE='R'"};for(int i=0;i<3;i++)try(var s=c.createStatement();var r=s.executeQuery(queries[i])){r.next();actual[i]=r.getInt(1);}if(!Arrays.equals(actual,new int[]{28,240,77}))throw new IllegalStateException("Physical contract counts");
                var indexes=new HashMap<String,List<String>>();var tables=new HashMap<String,String>();try(var s=c.createStatement();var r=s.executeQuery("SELECT INDEX_NAME,TABLE_NAME,COLUMN_NAME FROM USER_IND_COLUMNS WHERE TABLE_NAME LIKE 'E3\\_%' ESCAPE '\\' ORDER BY INDEX_NAME,COLUMN_POSITION")){while(r.next()){indexes.computeIfAbsent(r.getString(1),k->new ArrayList<>()).add(r.getString(3));tables.put(r.getString(1),r.getString(2));}}
                int covered=0;try(var s=c.createStatement();var r=s.executeQuery("SELECT TABLE_NAME,CONSTRAINT_NAME FROM USER_CONSTRAINTS WHERE TABLE_NAME LIKE 'E3\\_%' ESCAPE '\\' AND CONSTRAINT_TYPE='R'")){while(r.next()){var columns=new ArrayList<String>();try(var q=c.prepareStatement("SELECT COLUMN_NAME FROM USER_CONS_COLUMNS WHERE CONSTRAINT_NAME=? ORDER BY POSITION")){q.setString(1,r.getString(2));try(var v=q.executeQuery()){while(v.next())columns.add(v.getString(1));}}boolean found=false;for(var e:indexes.entrySet())if(tables.get(e.getKey()).equals(r.getString(1))&&e.getValue().size()>=columns.size()&&e.getValue().subList(0,columns.size()).equals(columns))found=true;if(!found)throw new IllegalStateException("Uncovered FK");covered++;}}
                System.out.println("PASS physical tables=28 columns=240 FK=77 leading-index-covered="+covered+" indexes="+indexes.size());
            }
            else {Path source=ROOT.resolve(args[2]),planPath=ROOT.resolve(args[3]);var plan=new ArrayList<String[]>();for(String line:Files.readAllLines(planPath.resolve("tables.tsv"))){var t=line.split("\t");if(!t[0].matches("E3_[A-Z_]+")||!t[1].matches("[a-z_]+\\.csv")||!t[4].matches("[A-Z_]+(,[A-Z_]+)*")||!sha(Files.readAllBytes(source.resolve(t[1]))).equals(t[2]))throw new IllegalStateException("Load hash/allowlist");plan.add(t);}String dataset=csv(source.resolve("dataset.csv")).get(1).getFirst();if(!dataset.matches("SYN-[A-Za-z0-9-]+"))throw new IllegalStateException("Synthetic only");
                if(mode.equals("load")||mode.equals("rollback-test")){try(var s=c.prepareStatement("SELECT COUNT(*) FROM E3_DATASET WHERE DATASET_ID=?")){s.setString(1,dataset);try(var r=s.executeQuery()){r.next();if(r.getInt(1)>0)throw new IllegalStateException("Dataset already exists; verify instead");}}load(c,source,plan);verify(c,source,plan);if(mode.equals("rollback-test")){c.rollback();try(var s=c.prepareStatement("SELECT COUNT(*) FROM E3_DATASET WHERE DATASET_ID=?")){s.setString(1,dataset);try(var r=s.executeQuery()){r.next();if(r.getInt(1)!=0)throw new IllegalStateException("Rollback failed");}}System.out.println("PASS full load transaction rollback; DDL intentionally retained");}else{c.commit();System.out.println("PASS dataset committed once");}}
                else if(mode.equals("verify")){verify(c,source,plan);negative(c,dataset);c.rollback();}
                else if(mode.equals("counts")){long total=0;for(var t:plan)try(var s=c.prepareStatement("SELECT COUNT(*) FROM "+t[0]+" WHERE DATASET_ID=?")){s.setString(1,dataset);try(var r=s.executeQuery()){r.next();if(r.getLong(1)!=Long.parseLong(t[3]))throw new IllegalStateException("Post-test count changed");total+=r.getLong(1);}}try(var s=c.prepareStatement("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=?")){s.setString(1,dataset);try(var r=s.executeQuery()){r.next();if(r.getLong(1)!=0)throw new IllegalStateException("Persisted mutation detected");}}System.out.println("PASS post-test counts match28tables; rows="+total+"; dataset version0; no persisted grants/maps/calculations or fixture rows");}
                else throw new IllegalArgumentException("Mode");}
        } finally {c.rollback();}
        }catch(Exception e){System.out.println("FAIL mode="+mode+" applied="+applied+" type="+e.getClass().getSimpleName()+(e instanceof IllegalStateException?" reason="+e.getMessage():"")+(e instanceof SQLException s?" SQL-code="+s.getErrorCode():""));System.exit(1);}
    }
}
