package dev.stick.validation;

/** Structure-only constraints for native slot hitboxes, shared by the client and offline authoring tools. */
public final class NativeSlotStructure {
    private NativeSlotStructure() {}

    public enum Problem {
        SCROLLING("scroll-list", "A native menu slot cannot be inside a scroll-list. Move the slot outside the scrolling region."),
        DISABLED("disabled", "A native menu slot cannot be disabled by the template. Let the server menu control access.");

        private final String attribute;
        private final String description;

        Problem(String attribute, String description) {
            this.attribute = attribute;
            this.description = description;
        }

        public String attribute() { return attribute; }
        public String description() { return description; }
    }

    /** Test the rendered slot, using the same flag semantics as other native widgets. */
    public static Problem inspect(boolean inScroll, String disabled) {
        if (inScroll) return Problem.SCROLLING;
        return Boolean.parseBoolean(disabled) ? Problem.DISABLED : null;
    }
}
