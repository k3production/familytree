package com.id.k3.familytree.person.entity;

import lombok.*;

import javax.persistence.*;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Person {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id;
    private String name;
    private String alias;
    private LocalDate birthday;
    private PersonSex sex;

    @Builder.Default
    @ManyToMany(cascade = {
            CascadeType.PERSIST,
            CascadeType.MERGE
    })
    private Set<Person> parents = new HashSet<>();

    @Builder.Default
    @ManyToMany(cascade = {
            CascadeType.PERSIST,
            CascadeType.MERGE
    })
    private Set<Person> spouses = new HashSet<>();

    @Builder.Default
    @ManyToMany(mappedBy = "parents", cascade = {
            CascadeType.PERSIST,
            CascadeType.MERGE
    })
    private Set<Person> children = new HashSet<>();


    @Transient
    private Set<Long> parentIds;
    @Transient
    private Set<Long> childrenIds;
}
