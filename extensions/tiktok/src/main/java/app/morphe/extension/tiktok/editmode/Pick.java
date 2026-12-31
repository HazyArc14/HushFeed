/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.extension.tiktok.editmode;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;

import androidx.annotation.Nullable;

import app.morphe.extension.tiktok.editmode.EditScreens.Section;
import app.morphe.extension.tiktok.settings.L10n;

import java.util.ArrayList;
import java.util.List;

/** Something the picker offers: an element, or without one a whole section. */
final class Pick {
    /** The section it's in, which is the one its settings or its report open in. */
    final Section section;
    @Nullable final ScreenElement element;
    /** The others on the screen that look the same. */
    final List<ScreenElement> alike = new ArrayList<>();
    final int settings;
    /** For its report. */
    @Nullable Bitmap picture;
    private final Rect outline;

    /** @param outline where the section is */
    Pick(Section section, @Nullable ScreenElement element, int settings, Rect outline) {
        this.section = section;
        this.element = element;
        this.settings = settings;
        this.outline = outline;
    }

    /** Where it is now, and then the others like it. Empty once it's gone from the screen. */
    List<Rect> places() {
        List<Rect> places = new ArrayList<>();
        if (element == null) {
            places.add(outline);
            return places;
        }
        List<ScreenElement> all = new ArrayList<>(alike);
        all.add(0, element);
        for (ScreenElement each : all) {
            Rect at = ElementFinder.placeOf(each.view, each.area);
            if (at != null) places.add(at);
        }
        return places;
    }

    /** What opens when no setting is about it. A section shows its elements either way. */
    boolean isReport() {
        return element != null && settings == 0;
    }

    String title(Context context) {
        return element == null ? EditScreens.title(context, section) : element.title(context);
    }

    /** What a choice of it leads to. */
    String about(Context context) {
        if (settings == 0) {
            return element != null ? L10n.t(context, "No setting yet, opens a report")
                    : L10n.t(context, "Nothing here has a Hushfeed setting yet");
        }
        String count = L10n.quantity(context, settings, "1 setting", "%1$d settings");
        return element == null ? count : L10n.f(context, "%1$s, %2$s", count, EditScreens.title(context, section));
    }
}
