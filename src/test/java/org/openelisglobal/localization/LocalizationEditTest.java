package org.openelisglobal.localization;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;
import org.openelisglobal.localization.valueholder.Localization;

/**
 * An edit from a settings form (Admin > Site Information) changes only the
 * languages that were filled in. Other languages are neither blanked nor given
 * a copy of the English text.
 */
public class LocalizationEditTest {

    private static Localization stored() {
        Localization stored = new Localization();
        stored.setLocalizedValue("en", "Test LIMS");
        stored.setLocalizedValue("fr", "Test LIMS");
        return stored;
    }

    @Test
    public void takesTheTypedLanguages() {
        Localization stored = stored();
        Localization edited = new Localization();
        edited.setEnglish("Datamake LMS");
        edited.setFrench("Datamake LMS FR");

        stored.applyEditedValues(edited);

        assertEquals("Datamake LMS", stored.getLocalizedValue("en"));
        assertEquals("Datamake LMS FR", stored.getLocalizedValue("fr"));
    }

    @Test
    public void keepsALanguageLeftBlank() {
        Localization stored = stored();
        Localization edited = new Localization();
        edited.setEnglish("Datamake LMS");
        edited.setFrench("");

        stored.applyEditedValues(edited);

        assertEquals("Datamake LMS", stored.getLocalizedValue("en"));
        assertEquals("Test LIMS", stored.getLocalizedValue("fr"));
    }

    @Test
    public void addsNoLanguageThatWasNotTyped() {
        Localization stored = stored();
        Localization edited = new Localization();
        edited.setEnglish("Datamake LMS");
        edited.setLocalizedValue("", "Datamake LMS");

        stored.applyEditedValues(edited);

        assertEquals(2, stored.getValues().size());
        assertFalse(stored.getValues().containsKey(""));
        assertFalse(stored.getValues().containsKey("es"));
    }
}
