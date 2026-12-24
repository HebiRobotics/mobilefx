package us.hebi.mobile.incubator.bluetooth;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Selects the advertisements that a scan reports. An advertisement passes if it contains one of the services and if the
 * name starts with the prefix. A filter without services accepts all services, and a filter without a prefix accepts
 * all names.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class ScanFilter {

    /** Lets every advertisement pass */
    public static final ScanFilter ALL = new ScanFilter(Set.of(), null);

    /**
     * @param services the services to look for. One of them is enough for an advertisement to pass. 16 bit services
     *                 need the full UUID, e.g., 0000180d-0000-1000-8000-00805f9b34fb for 180D.
     */
    public ScanFilter withServices(UUID... services) {
        Set<UUID> set = new LinkedHashSet<>();
        for (UUID service : services) {
            set.add(Objects.requireNonNull(service, "service"));
        }
        return new ScanFilter(Collections.unmodifiableSet(set), namePrefix);
    }

    /**
     * @param prefix the start of the name, case sensitive. Null also lets advertisements without a name pass.
     */
    public ScanFilter withNamePrefix(String prefix) {
        return new ScanFilter(services, prefix);
    }

    /**
     * @return the services to look for, empty for any
     */
    public Set<UUID> getServices() {
        return services;
    }

    /**
     * @return the start of the name, null for any name or none
     */
    public String getNamePrefix() {
        return namePrefix;
    }

    boolean matches(ScanResult result) {
        if (namePrefix != null && (result.getName() == null || !result.getName().startsWith(namePrefix))) {
            return false;
        }
        return services.isEmpty() || !Collections.disjoint(services, result.getServices());
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ScanFilter)) {
            return false;
        }
        ScanFilter other = (ScanFilter) obj;
        return services.equals(other.services) && Objects.equals(namePrefix, other.namePrefix);
    }

    @Override
    public int hashCode() {
        return Objects.hash(services, namePrefix);
    }

    @Override
    public String toString() {
        return "ScanFilter{services=" + services + ", namePrefix=" + namePrefix + "}";
    }

    private ScanFilter(Set<UUID> services, String namePrefix) {
        this.services = services;
        this.namePrefix = namePrefix;
    }

    private final Set<UUID> services;
    private final String namePrefix;

}
