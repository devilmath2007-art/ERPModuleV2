package jin.boot.erp.entity;

import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "ACCOUNT_PERMISSION", uniqueConstraints =
        @UniqueConstraint(name = "UK_ACCOUNT_PERMISSION", columnNames = {"ACCOUNT_ID", "PERMISSION_ID"}))
public class AccountPermission {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "account_permission_seq_gen")
    @SequenceGenerator(name = "account_permission_seq_gen", sequenceName = "ACCOUNT_PERMISSION_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ACCOUNT_ID", nullable = false,
            foreignKey = @ForeignKey(name = "FK_ACCOUNT_PERMISSION_ACCOUNT"))
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "PERMISSION_ID", nullable = false,
            foreignKey = @ForeignKey(name = "FK_ACCOUNT_PERMISSION_MASTER"))
    private Permission permission;

    protected AccountPermission() {}

    public AccountPermission(Account account, Permission permission) {
        this.account = Objects.requireNonNull(account);
        this.permission = Objects.requireNonNull(permission);
    }

    public Long getId() { return id; }
    public Account getAccount() { return account; }
    public Permission getPermission() { return permission; }
}
