package ua.kpi.expenses.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * JPA entity for table {@code categories}.
 * A category without an owner is global; a category with an owner is personal.
 * The owner is a user of the User Service, referenced by id only (separate database).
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

    @Column(name = "user_id")
    private Long ownerId;

    protected CategoryEntity() {
        // required by JPA
    }

    /**
     * Creates a category.
     *
     * @param name    category name
     * @param ownerId id of the owner, or null for a global category
     */
    public CategoryEntity(String name, Long ownerId) {
        this.name = name;
        this.ownerId = ownerId;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    /**
     * Tells whether the category can be seen and used by the given user.
     *
     * @param userId id of the user
     * @return true for global categories and for personal categories of that user
     */
    public boolean isVisibleTo(Long userId) {
        return ownerId == null || ownerId.equals(userId);
    }
}
