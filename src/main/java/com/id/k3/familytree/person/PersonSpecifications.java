package com.id.k3.familytree.person;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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
            addContainsIgnoreCase(predicates, root.get("placeOfBirth"), criteria.placeOfBirth(), cb);
            addContainsIgnoreCase(predicates, root.get("address"), criteria.address(), cb);

            if (criteria.sex() != null) {
                predicates.add(cb.equal(root.get("sex"), criteria.sex()));
            }
            if (criteria.dateOfBirth() != null) {
                predicates.add(cb.equal(root.get("dateOfBirth"), criteria.dateOfBirth()));
            }
            if (criteria.bornFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dateOfBirth"), criteria.bornFrom()));
            }
            if (criteria.bornTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dateOfBirth"), criteria.bornTo()));
            }

            if (StringUtils.hasText(criteria.fieldName()) || StringUtils.hasText(criteria.fieldValue())) {
                Subquery<Long> subquery = query.subquery(Long.class);
                Root<PersonAdditionalFieldValue> valueRoot = subquery.from(PersonAdditionalFieldValue.class);
                Join<PersonAdditionalFieldValue, AdditionalFieldDefinition> defJoin =
                        valueRoot.join("fieldDefinition");

                List<Predicate> subPredicates = new ArrayList<>();
                subPredicates.add(cb.equal(valueRoot.get("person").get("id"), root.get("id")));

                if (StringUtils.hasText(criteria.fieldName())) {
                    subPredicates.add(cb.equal(
                            cb.lower(defJoin.get("name")),
                            criteria.fieldName().trim().toLowerCase(Locale.ROOT)));
                }
                if (StringUtils.hasText(criteria.fieldValue())) {
                    subPredicates.add(cb.like(
                            cb.lower(valueRoot.get("stringValue")),
                            containsPattern(criteria.fieldValue()),
                            LIKE_ESCAPE));
                }

                subquery.select(valueRoot.get("id")).where(subPredicates.toArray(Predicate[]::new));
                predicates.add(cb.exists(subquery));
            }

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
