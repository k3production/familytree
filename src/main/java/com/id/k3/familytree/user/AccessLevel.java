package com.id.k3.familytree.user;

import java.util.List;

/**
 * Access granularity granted to a user for a specific {@link ControllerModule}.
 */
public enum AccessLevel {
    READ,
    READ_WRITE;

    public List<String> authoritiesFor(ControllerModule module) {
        return switch (this) {
            case READ -> List.of(module.readAuthority());
            case READ_WRITE -> List.of(module.readAuthority(), module.writeAuthority());
        };
    }
}
