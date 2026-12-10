package rw.ragis.security;

/**
 * Geographic scope of an institutional user, from the admin-managed {@code jurisdiction_province}
 * and {@code jurisdiction_district} claims.
 *
 * <ul>
 *   <li>district set - that district only (province must also match when given)</li>
 *   <li>province set, no district - the whole province</li>
 *   <li>province {@code NATIONAL} - all of Rwanda (must be granted explicitly)</li>
 *   <li>nothing set - no geographic scope at all (fail closed)</li>
 * </ul>
 */
public record Jurisdiction(String province, String district) {

    public static final String NATIONAL = "NATIONAL";
    public static final Jurisdiction NONE = new Jurisdiction(null, null);

    public Jurisdiction {
        province = normalise(province);
        district = normalise(district);
    }

    public boolean isNational() {
        return NATIONAL.equalsIgnoreCase(province) && district == null;
    }

    public boolean isEmpty() {
        return province == null && district == null;
    }

    /** Whether a location in the given province and district lies inside this jurisdiction. */
    public boolean covers(String provinceName, String districtName) {
        if (isEmpty()) {
            return false;
        }
        if (isNational()) {
            return true;
        }
        if (district != null) {
            boolean provinceOk = province == null || province.equalsIgnoreCase(provinceName);
            return provinceOk && district.equalsIgnoreCase(districtName);
        }
        return province.equalsIgnoreCase(provinceName);
    }

    private static String normalise(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String collapsed = value.strip().replaceAll("\\s+", " ");
        return collapsed.equalsIgnoreCase(NATIONAL) ? NATIONAL : collapsed;
    }
}
