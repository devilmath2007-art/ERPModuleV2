package jin.boot.erp.repository;

import java.util.List;
import java.util.Optional;
import jin.boot.erp.entity.Emp;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmpRepository extends JpaRepository<Emp, Integer> {
    @EntityGraph(attributePaths = "department")
    List<Emp> findAllByOrderByEmpnoAsc();

    @Override
    @EntityGraph(attributePaths = "department")
    Optional<Emp> findById(Integer id);
}
