package com.id.k3.familytree.person;

import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/**
 * JPA Criteria specifications for dynamic person search.
 */
public final class PersonSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private PersonSpecifications() {}

    public static Specification<Person> matchesCriteria(PersonSearchCriteria criteria) {
        return (root, query, cb) -> {
            if (criteria == null) {
                return cb.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();
            addContainsIgnoreCase(predicates, root.get("fullName"), criteria.fullName(), cb);
            addContainsIgnoreCase(predicates, root.get("alias"), criteria.alias(), cb);

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addContainsIgnoreCase(
            List<Predicate> predicates,
            jakarta.persistence.criteria.Expression<String> path,
            String value,
            jakarta.persistence.criteria.CriteriaBuilder cb) {
        if (StringUtils.hasText(value)) {
            predicates.add(cb.like(cb.lower(path), containsPattern(value), LIKE_ESCAPE));
        }
    }

    private static String containsPattern(String raw) {
        String normalized = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + normalized + "%";
    }
}
