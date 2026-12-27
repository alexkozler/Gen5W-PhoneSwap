package com.gen5w.phoneswap;

import java.util.List;

interface Projection {
    final class Phone {
        final String address;
        final String name;
        final int type;
        final boolean current;
        final boolean supported;
        final boolean available;

        Phone(String address, String name, int type, boolean current, boolean supported,
                boolean available) {
            this.address = address;
            this.name = name;
            this.type = type;
            this.current = current;
            this.supported = supported;
            this.available = available;
        }

        boolean selectable() {
            return !current && supported && available;
        }

        String projectionName() {
            return type == 1 ? "Apple CarPlay" : type == 2 ? "Android Auto" : "Phone projection";
        }

        String status() {
            if (current) return "Currently connected";
            if (!supported) return "Unavailable for projection";
            return available ? "Available" : "Not connected";
        }
    }

    final class Snapshot {
        final int profile;
        final boolean busy;
        final List<Phone> phones;

        Snapshot(int profile, boolean busy, List<Phone> phones) {
            this.profile = profile;
            this.busy = busy;
            this.phones = phones;
        }

        Phone find(String address) {
            for (Phone phone : phones) {
                if (phone.address.equalsIgnoreCase(address)) return phone;
            }
            return null;
        }
    }

    Snapshot read() throws Exception;

    void requestSwap(String address, int profile, int type) throws Exception;
}
