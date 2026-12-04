package jin.boot.erp.entity;

import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "PERMISSIONS", uniqueConstraints =
        @UniqueConstraint(name = "UK_PERMISSIONS_CODE", columnNames = "PERMISSION_CODE"))
public class Permission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "PERMISSION_ID")
    private Long permissionId;

    @Column(name = "PERMISSION_CODE", nullable = false, length = 30)
    private String permissionCode;

    @Column(name = "PERMISSION_NAME", nullable = false, length = 50)
    private String permissionName;

    protected Permission() {}

    public Permission(String permissionCode, String permissionName) {
        this.permissionCode = Objects.requireNonNull(permissionCode);
        this.permissionName = Objects.requireNonNull(permissionName);
    }

    public Long getPermissionId() { return permissionId; }
    public String getPermissionCode() { return permissionCode; }
    public String getPermissionName() { return permissionName; }
}
