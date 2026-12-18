package com.sevennstack.autostay.shared.domain.enums;

public enum Role {
    ADMINISTRATOR("Administrador"),
    MANAGER("Gerente"),
    RECEPTIONIST("Recepcionista"),
    HOUSEKEEPER("Camarera"),
    KITCHEN("Cocina");

    private final String name;

    Role(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public static Role fromName(String name) {
        for (Role role : values()) {
            if (role.name.equals(name)) {
                return role;
            }
        }
        throw new IllegalArgumentException("Unknown role name: " + name);
    }
}
