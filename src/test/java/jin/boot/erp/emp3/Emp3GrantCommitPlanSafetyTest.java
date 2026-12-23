package jin.boot.erp.emp3;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

/** Pure identity guard checks. No JDBC, HTTP listener, file creation or COMMIT. */
class Emp3GrantCommitPlanSafetyTest {
    final String run="1".repeat(32),grant=UUID.randomUUID().toString(),revoke=UUID.randomUUID().toString();
    Emp3GrantCommitSseOracleTest.Plan plan(long actor,String dataset,String actorName,String targetName,String revokeKey,List<String> hashes){
        return new Emp3GrantCommitSseOracleTest.Plan(run,dataset,"GC6_ORG",actor,actor+1,actorName,targetName,
                LocalDate.parse("2026-01-01"),LocalDate.parse("2027-01-01"),grant,revokeKey,hashes);
    }
    Emp3GrantCommitSseOracleTest.Plan valid(){return plan(900_000_000_001L,"GC6_"+run.substring(0,24),"gc6_"+run+"_dev","gc6_"+run+"_op",revoke,Collections.nCopies(4,"a".repeat(64)));}
    @Test void explicitlyOwnedPlanIsAccepted(){assertThatCode(()->Emp3GrantCommitSseOracleTest.validate(valid())).doesNotThrowAnyException();}
    @Test void existingAccountIdsAndNamesCannotBeCleanupTargets(){
        assertThatThrownBy(()->Emp3GrantCommitSseOracleTest.validate(plan(1,valid().dataset(),valid().developerName(),valid().operatorName(),revoke,valid().baseline()))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->Emp3GrantCommitSseOracleTest.validate(plan(valid().developer(),valid().dataset(),"devil2026","test1204",revoke,valid().baseline()))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void originalDatasetCannotBeCleanupTarget(){
        assertThatThrownBy(()->Emp3GrantCommitSseOracleTest.validate(plan(valid().developer(),"SYN-full-009a46312bca",valid().developerName(),valid().operatorName(),revoke,valid().baseline()))).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void reusedAuditKeysOrMissingPreservationDigestsAreRejected(){
        assertThatThrownBy(()->Emp3GrantCommitSseOracleTest.validate(plan(valid().developer(),valid().dataset(),valid().developerName(),valid().operatorName(),grant,valid().baseline()))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->Emp3GrantCommitSseOracleTest.validate(plan(valid().developer(),valid().dataset(),valid().developerName(),valid().operatorName(),revoke,List.of()))).isInstanceOf(IllegalArgumentException.class);
    }
}
