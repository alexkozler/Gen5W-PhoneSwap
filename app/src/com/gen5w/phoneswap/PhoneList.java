package com.gen5w.phoneswap;

import java.util.List;

/** What the car says about its paired phones at one moment. */
final class PhoneList {
    /** The driver profile the phones were read for. */
    final int profile;
    /** Projection is starting, or the car cannot say yet on which phone it runs. */
    final boolean busy;
    final List<Phone> phones;

    PhoneList(int profile, boolean busy, List<Phone> phones) {
        this.profile = profile;
        this.busy = busy;
        this.phones = phones;
    }

    Phone find(String address) {
        for (Phone phone : phones) {
            if (phone.address.equals(address)) return phone;
        }
        return null;
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof PhoneList)) return false;
        PhoneList list = (PhoneList) other;
        return profile == list.profile && busy == list.busy && phones.equals(list.phones);
    }

    @Override public int hashCode() { return phones.hashCode(); }

    static final class Phone {
        /** The car's numbers for the two kinds of projection; 0 is a phone without either. */
        static final int CARPLAY = 1;
        static final int ANDROID_AUTO = 2;

        final String address;
        final String name;
        final int type;
        final boolean current;
        final boolean supported;
        final boolean available;

        Phone(String address, String name, int type, boolean current, boolean supported, boolean available) {
            this.address = address;
            this.name = name;
            this.type = type;
            this.current = current;
            this.supported = supported;
            this.available = available;
        }

        boolean selectable() { return !current && supported && available; }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Phone)) return false;
            Phone phone = (Phone) other;
            return address.equals(phone.address) && name.equals(phone.name) && type == phone.type
                    && current == phone.current && supported == phone.supported && available == phone.available;
        }

        @Override public int hashCode() { return address.hashCode(); }
    }
}
