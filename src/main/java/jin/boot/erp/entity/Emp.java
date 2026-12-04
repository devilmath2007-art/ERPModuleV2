package jin.boot.erp.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

@Entity
@Table(name = "EMP")
public class Emp {
    @Id @Column(name = "EMPNO", precision = 4)
    private Integer empno;
    @Column(name = "ENAME", length = 10)
    private String ename;
    @Column(name = "JOB", length = 9)
    private String job;
    @Column(name = "MGR", precision = 4)
    private Integer mgr;
    @Column(name = "HIREDATE")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime hiredate;
    @Column(name = "SAL", precision = 7, scale = 2)
    private BigDecimal sal;
    @Column(name = "COMM", precision = 7, scale = 2)
    private BigDecimal comm;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "DEPTNO")
    private Dept department;
    @Transient
    private Integer deptno;

    public Integer getEmpno() { return empno; }
    public void setEmpno(Integer empno) { this.empno = empno; }
    public String getEname() { return ename; }
    public void setEname(String ename) { this.ename = ename; }
    public String getJob() { return job; }
    public void setJob(String job) { this.job = job; }
    public Integer getMgr() { return mgr; }
    public void setMgr(Integer mgr) { this.mgr = mgr; }
    public LocalDateTime getHiredate() { return hiredate; }
    public void setHiredate(LocalDateTime hiredate) { this.hiredate = hiredate; }
    public BigDecimal getSal() { return sal; }
    public void setSal(BigDecimal sal) { this.sal = sal; }
    public BigDecimal getComm() { return comm; }
    public void setComm(BigDecimal comm) { this.comm = comm; }
    public Dept getDepartment() { return department; }
    public void setDepartment(Dept department) { this.department = department; }
    public Integer getDeptno() { return deptno != null ? deptno : department == null ? null : department.getDeptno(); }
    public void setDeptno(Integer deptno) { this.deptno = deptno; }
}
