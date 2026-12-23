package realclient.module.api.setting.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StringSettingTest {
    @Test void honorsPerSettingLengthAndNormalizesNull() {
        StringSetting setting = new StringSetting("test", "", 3);
        setting.set("12345");
        assertEquals("123", setting.get());
        setting.set(null);
        assertEquals("", setting.get());
    }

    @Test void legacyConstructorKeepsSixteenCharacterLimit() {
        StringSetting setting = new StringSetting("test", "12345678901234567890");
        assertEquals(16, setting.maxLength);
        assertEquals("1234567890123456", setting.get());
    }
}
