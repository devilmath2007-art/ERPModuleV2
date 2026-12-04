package jin.boot.erp.repository;

import jin.boot.erp.entity.AccountPermission;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountPermissionRepository extends JpaRepository<AccountPermission, Long> {
    @Query("select ap.permission.permissionCode from AccountPermission ap where ap.account.id = :accountId")
    List<String> findPermissionCodesByAccountId(@Param("accountId") Long accountId);

    @Query("select ap from AccountPermission ap join fetch ap.permission where ap.account.id = :accountId")
    List<AccountPermission> findAssignments(@Param("accountId") Long accountId);

    interface PermissionCount { Long getAccountId(); long getPermissionCount(); }
    @Query("select ap.account.id as accountId, count(ap) as permissionCount from AccountPermission ap group by ap.account.id")
    List<PermissionCount> countByAccount();
}
