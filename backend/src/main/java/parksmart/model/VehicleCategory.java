package parksmart.model;

import java.util.Locale;

/**
 * The four vehicle categories. Each category (except STANDARD) has one
 * "designated" space type that it prefers and is allowed to use.
 */
public enum VehicleCategory {
    STANDARD(null),
    ACCESSIBLE(SpaceType.ACCESSIBLE),
    EV(SpaceType.EV_CHARGING),
    VIP(SpaceType.VIP);

    private final SpaceType designatedSpaceType;

    VehicleCategory(SpaceType designatedSpaceType) {
        this.designatedSpaceType = designatedSpaceType;
    }

    /** The reserved space type this category may use, or null for STANDARD. */
    public SpaceType getDesignatedSpaceType() {
        return designatedSpaceType;
    }

    /** ACCESSIBLE needs a permit number and VIP needs a membership code. */
    public boolean needsEligibilityInfo() {
        return this == ACCESSIBLE || this == VIP;
    }

    /** Converts text such as "ev" into a category; throws IllegalArgumentException if unknown. */
    public static VehicleCategory parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Vehicle category is required.");
        }
        try {
            return VehicleCategory.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Unknown vehicle category '" + text + "'. Use STANDARD, ACCESSIBLE, EV or VIP.");
        }
    }
}
