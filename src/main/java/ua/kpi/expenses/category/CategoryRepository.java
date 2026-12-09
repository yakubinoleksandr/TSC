package ua.kpi.expenses.category;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data repository for categories.
 */
public interface CategoryRepository extends JpaRepository<CategoryEntity, Long> {

    /**
     * Returns global categories only.
     *
     * @return global categories ordered by id
     */
    @Query("select c from CategoryEntity c where c.owner is null order by c.id")
    List<CategoryEntity> findGlobal();

    /**
     * Returns global categories plus personal categories of the given user.
     *
     * @param userId id of the user
     * @return visible categories ordered by id
     */
    @Query("select c from CategoryEntity c left join c.owner o where o is null or o.id = :userId order by c.id")
    List<CategoryEntity> findVisibleTo(@Param("userId") Long userId);
}
