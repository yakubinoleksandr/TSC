package ua.kpi.expenses.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import ua.kpi.expenses.user.UserEntity;

/**
 * JPA entity for table {@code categories}.
 * A category without an owner is global; a category with an owner is personal.
 */
@Entity
@Table(name = "categories")
public class CategoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne
    @JoinColumn(name = "user_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private UserEntity owner;

    protected CategoryEntity() {
        // required by JPA
    }

    /**
     * Creates a category.
     *
     * @param name  category name
     * @param owner owner of the category, or null for a global category
     */
    public CategoryEntity(String name, UserEntity owner) {
        this.name = name;
        this.owner = owner;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public UserEntity getOwner() {
        return owner;
    }

    /**
     * Tells whether the category can be seen and used by the given user.
     *
     * @param userId id of the user
     * @return true for global categories and for personal categories of that user
     */
    public boolean isVisibleTo(Long userId) {
        return owner == null || owner.getId().equals(userId);
    }
}
