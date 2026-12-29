package com.elpisclient;

/** Un reglage d'un mod : interrupteur, curseur, couleur, choix ou touche. */
public class Setting {
    public enum Type { BOOL, SLIDER, COLOR, CHOICE, KEY, TEXT }

    public static final int[] PALETTE = {
        0xFFFFFFFF, 0xFFE4163A, 0xFFFF8A3D, 0xFFFFD84D, 0xFF9BE15D, 0xFF3DDC84,
        0xFF4DD8E6, 0xFF4D8DFF, 0xFFA66BFF, 0xFFFF6FB5, 0xFFB0B0B8, 0xFF1A1A1A
    };

    public int[] palette = PALETTE;

    public final String id;
    public final String label;
    public final Type type;
    public final double def;
    public double value;
    /** Reglage TEXT : le texte ecrit par le joueur. */
    public String text = "";
    public String defText = "";
    public double min;
    public double max = 1;
    public double step = 1;
    public String suffix = "";
    public String[] choices = new String[0];

    private Setting(String id, String label, Type type, double def) {
        this.id = id;
        this.label = label;
        this.type = type;
        this.def = def;
        this.value = def;
    }

    public static Setting bool(String id, String label, boolean def) {
        return new Setting(id, label, Type.BOOL, def ? 1 : 0);
    }

    public static Setting slider(String id, String label, double min, double max, double step, double def, String suffix) {
        Setting s = new Setting(id, label, Type.SLIDER, def);
        s.min = min;
        s.max = max;
        s.step = step;
        s.suffix = suffix;
        return s;
    }

    public static Setting color(String id, String label, int def) {
        return new Setting(id, label, Type.COLOR, (double) (def & 0xFFFFFFFFL));
    }

    public Setting palette(int[] colors) {
        this.palette = colors;
        return this;
    }

    public static Setting choice(String id, String label, int def, String... choices) {
        Setting s = new Setting(id, label, Type.CHOICE, def);
        s.choices = choices;
        return s;
    }

    public static Setting key(String id, String label, int def) {
        return new Setting(id, label, Type.KEY, def);
    }

    public static Setting text(String id, String label, String def) {
        Setting s = new Setting(id, label, Type.TEXT, 0);
        s.text = def;
        s.defText = def;
        return s;
    }

    public boolean bool() {
        return value >= 0.5;
    }

    public int intValue() {
        return (int) Math.round(value);
    }

    public float floatValue() {
        return (float) value;
    }

    public int color() {
        return (int) (long) value;
    }

    public String choice() {
        int i = intValue();
        if (choices.length == 0) return "";
        if (i < 0 || i >= choices.length) i = 0;
        return choices[i];
    }

    public void set(double v) {
        if (type == Type.SLIDER) {
            if (step > 0) v = Math.round((v - min) / step) * step + min;
            v = Math.max(min, Math.min(max, v));
        } else if (type == Type.CHOICE && choices.length > 0) {
            int n = choices.length;
            v = ((((int) Math.round(v)) % n) + n) % n;
        }
        this.value = v;
    }

    public void reset() {
        this.value = def;
        this.text = defText;
    }

    public String display() {
        switch (type) {
            case BOOL:
                return bool() ? "On" : "Off";
            case SLIDER:
                if (step >= 1) return intValue() + suffix;
                return String.format("%.1f", value) + suffix;
            case CHOICE:
                return choice();
            case KEY:
                return intValue() <= 0 ? "None" : Ui.keyName(intValue());
            case TEXT:
                return text;
            default:
                return "";
        }
    }
}
