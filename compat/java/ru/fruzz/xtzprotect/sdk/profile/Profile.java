package ru.fruzz.xtzprotect.sdk.profile;

/** Offline profile for the standalone build, without the proprietary SDK. */
public final class Profile {
    private Profile() {} 
    public static String login = null;
    public static int uid = 0;
    public static String token = null;
    public static Role role = null;
    public static java.util.Date subscriptionEnd = null;
    public enum Role { LOCAL; public String getName() { return name(); } }
}
