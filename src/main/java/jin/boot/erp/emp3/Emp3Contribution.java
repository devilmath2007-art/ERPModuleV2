package jin.boot.erp.emp3;
import java.math.*;import java.util.*;import java.security.MessageDigest;import java.nio.charset.StandardCharsets;
/** Approved source shares only. Largest remainder conserves signed currency cents exactly. */
public final class Emp3Contribution {
 public record Share(String id,String employee,String kind,BigDecimal share) {}
 static String tie(String outcome,String row){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("[\""+Emp3Service.id(outcome)+"\",\""+Emp3Service.id(row)+"\"]").getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA256 unavailable");}}
 public static Map<String,BigDecimal> apportion(String outcome,BigDecimal amount,List<Share> rows){
  if(rows.isEmpty()||rows.size()>10000||amount.scale()>2)throw new IllegalArgumentException("Currency/share limits");BigDecimal sum=BigDecimal.ZERO;var ids=new HashSet<String>();for(var r:rows){if(!ids.add(r.id)||r.share==null||r.share.signum()<=0)throw new IllegalArgumentException("Share domain");sum=sum.add(r.share);}if(sum.compareTo(BigDecimal.ONE)!=0)throw new IllegalArgumentException("Shares must sum one");
  BigDecimal cents=amount.abs().movePointRight(2);var floors=new ArrayList<BigInteger>();var remainders=new ArrayList<BigDecimal>();BigInteger used=BigInteger.ZERO;
  for(var row:rows){BigDecimal quota=cents.multiply(row.share);BigInteger floor=quota.toBigInteger();floors.add(floor);remainders.add(quota.subtract(new BigDecimal(floor)));used=used.add(floor);}
  var order=new ArrayList<Integer>();for(int i=0;i<rows.size();i++)order.add(i);order.sort(Comparator.<Integer,BigDecimal>comparing(remainders::get).reversed().thenComparing(i->tie(outcome,rows.get(i).id)));
  int remainder=cents.toBigIntegerExact().subtract(used).intValueExact();for(int k=0;k<remainder;k++){int i=order.get(k);floors.set(i,floors.get(i).add(BigInteger.ONE));}
  var result=new LinkedHashMap<String,BigDecimal>();for(int i=0;i<rows.size();i++)result.put(rows.get(i).id,new BigDecimal(floors.get(i).multiply(BigInteger.valueOf(amount.signum())),2));return result;
 }
}
