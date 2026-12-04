package com.noamtoder.browser;

import java.util.HashMap;
import java.util.Locale;

/** NoamBrowser's words in Hebrew. English is the key; when the phone is in Hebrew (or the user picks it), Hebrew is shown. */
public final class T {
    private static final HashMap<String, String> HE = new HashMap<>();
    public static boolean hebrew = "iw".equals(Locale.getDefault().getLanguage()) || "he".equals(Locale.getDefault().getLanguage());

    public static void setLanguage(String lang) {
        if ("he".equals(lang)) hebrew = true;
        else if ("en".equals(lang)) hebrew = false;
        else hebrew = "iw".equals(Locale.getDefault().getLanguage()) || "he".equals(Locale.getDefault().getLanguage());
    }
    public static String t(String en) { if (!hebrew) return en; String h = HE.get(en); return h == null ? en : h; }
    /** t() with {0} {1}… filled in */
    public static String f(String en, Object... args) { String s = t(en); for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i])); return s; }

    private static void he(String en, String he) { HE.put(en, he); }
    static {
        he("Search or type a web address", "חיפוש או כתובת אתר");
        he("New tab", "כרטיסייה חדשה");
        he("New private tab", "כרטיסייה פרטית חדשה");
        he("Private tab", "כרטיסייה פרטית");
        he("Forward", "קדימה");
        he("Reload", "רענון");
        he("Bookmark this page", "הוספה למועדפים");
        he("Edit bookmark", "עריכת מועדף");
        he("Share", "שיתוף");
        he("Find in page", "חיפוש בדף");
        he("Desktop site", "אתר למחשב");
        he("Reader view", "תצוגת קריאה");
        he("Add to home screen", "הוספה למסך הבית");
        he("Bookmarks", "מועדפים");
        he("History", "היסטוריה");
        he("Downloads", "הורדות");
        he("Passwords", "סיסמאות");
        he("Settings", "הגדרות");
        he("NoamAccount", "חשבון NoamAccount");
        he("Blocked on this page: {0}", "נחסמו בדף הזה: {0}");
        he("{0} ads and trackers blocked on this page", "{0} פרסומות ורכיבי מעקב נחסמו בדף הזה");
        he("Close", "סגירה");
        he("Cancel", "ביטול");
        he("Save", "שמירה");
        he("Delete", "מחיקה");
        he("Open", "פתיחה");
        he("Copy", "העתקה");
        he("Copied", "הועתק");
        he("OK", "אישור");
        he("Allow", "אישור");
        he("Block", "חסימה");
        he("Never", "אף פעם");
        he("Not now", "לא עכשיו");
        he("Done", "סיום");
        he("Tabs", "כרטיסיות");
        he("Close all", "סגירת הכול");
        he("Open in new tab", "פתיחה בכרטיסייה חדשה");
        he("Open in private tab", "פתיחה בכרטיסייה פרטית");
        he("Copy link", "העתקת קישור");
        he("Share link", "שיתוף קישור");
        he("Open image in new tab", "פתיחת התמונה בכרטיסייה חדשה");
        he("Download image", "הורדת התמונה");
        he("Copy image address", "העתקת כתובת התמונה");
        he("Opened in a new tab", "נפתח בכרטיסייה חדשה");
        he("Bookmarked", "נוסף למועדפים");
        he("Bookmark removed", "הוסר מהמועדפים");
        he("No bookmarks yet", "אין עדיין מועדפים");
        he("No history yet", "אין עדיין היסטוריה");
        he("Bookmarks bar", "סרגל המועדפים");
        he("Name", "שם");
        he("Folder", "תיקייה");
        he("Remove bookmark", "הסרה מהמועדפים");
        he("Clear history", "ניקוי היסטוריה");
        he("Search history", "חיפוש בהיסטוריה");
        he("Today", "היום");
        he("Yesterday", "אתמול");
        he("Earlier", "קודם");
        he("Search engine", "מנוע חיפוש");
        he("Block ads and trackers", "חסימת פרסומות ומעקב");
        he("Block third-party cookies", "חסימת עוגיות צד שלישי");
        he("Reopen my tabs when I start", "פתיחה מחדש של הכרטיסיות שלי");
        he("Offer to save passwords", "הצעה לשמור סיסמאות");
        he("Dark mode", "מצב כהה");
        he("Follow the phone", "לפי הטלפון");
        he("On", "פועל");
        he("Off", "כבוי");
        he("Language", "שפה");
        he("Text size", "גודל טקסט");
        he("Make NoamBrowser my default browser", "הגדרת NoamBrowser כדפדפן ברירת המחדל");
        he("Tap “Browser app” and pick NoamBrowser", "יש להקיש על „אפליקציית דפדפן” ולבחור NoamBrowser");
        he("Clear browsing data", "ניקוי נתוני גלישה");
        he("Cookies and site data", "עוגיות ונתוני אתרים");
        he("Cached images and files", "תמונות וקבצים במטמון");
        he("Clear", "ניקוי");
        he("Cleared", "נוקה");
        he("Check for updates", "בדיקת עדכונים");
        he("About NoamBrowser", "אודות NoamBrowser");
        he("You have the newest version.", "יש לך את הגרסה החדשה ביותר.");
        he("NoamBrowser {0} is available.", "NoamBrowser {0} זמין.");
        he("Update", "עדכון");
        he("Downloading the update…", "מוריד את העדכון…");
        he("Couldn’t check for updates.", "לא ניתן לבדוק עדכונים.");
        he("Allow NoamBrowser to install updates, then tap Update again.", "יש לאשר ל-NoamBrowser להתקין עדכונים, ואז להקיש שוב על עדכון.");
        he("A private browser by Noam. Ads and trackers are blocked, and nothing you do is sent to the developer.", "דפדפן פרטי מאת נעם. פרסומות ורכיבי מעקב נחסמים, ושום דבר ממה שאתה עושה לא נשלח למפתח.");
        he("Ads and trackers are blocked.", "פרסומות ורכיבי מעקב חסומים.");
        he("Private tab: NoamBrowser won’t save the sites you visit, and your logins here are separate.", "כרטיסייה פרטית: NoamBrowser לא שומר את האתרים שביקרת בהם, וההתחברויות כאן נפרדות.");
        he("Private tab: NoamBrowser won’t save the sites you visit.", "כרטיסייה פרטית: NoamBrowser לא שומר את האתרים שביקרת בהם.");
        he("Save password for {0}?", "לשמור את הסיסמה עבור {0}?");
        he("Update password for {0}?", "לעדכן את הסיסמה עבור {0}?");
        he("Password saved", "הסיסמה נשמרה");
        he("Fill login", "מילוי פרטי התחברות");
        he("Fill {0}", "מילוי {0}");
        he("No saved passwords yet. When you log in to a site, NoamBrowser offers to save it.", "אין עדיין סיסמאות שמורות. כשמתחברים לאתר, NoamBrowser מציע לשמור.");
        he("Show password", "הצגת הסיסמה");
        he("Copy password", "העתקת הסיסמה");
        he("Copy username", "העתקת שם המשתמש");
        he("Delete password", "מחיקת הסיסמה");
        he("Confirm it’s you", "אימות זהות");
        he("Unlock your phone to see your passwords", "יש לבטל את נעילת הטלפון כדי לראות את הסיסמאות");
        he("Sign in", "התחברות");
        he("Create account", "יצירת חשבון");
        he("Sign out", "התנתקות");
        he("Username", "שם משתמש");
        he("Password", "סיסמה");
        he("Sync now", "סנכרון עכשיו");
        he("Signing in… (this takes a few seconds)", "מתחבר… (זה לוקח כמה שניות)");
        he("Signed in as {0}", "מחובר בתור {0}");
        he("Last synced: {0}", "סונכרן לאחרונה: {0}");
        he("Never synced", "עוד לא סונכרן");
        he("Syncing…", "מסנכרן…");
        he("Synced", "סונכרן");
        he("Sync passwords", "סנכרון סיסמאות");
        he("Sync history", "סנכרון היסטוריה");
        he("Your devices", "המכשירים שלך");
        he("this phone", "הטלפון הזה");
        he("Sign in with the same NoamAccount as on your computer. Bookmarks, history and passwords sync, encrypted so only you can read them.", "יש להתחבר עם אותו NoamAccount כמו במחשב. מועדפים, היסטוריה וסיסמאות מסתנכרנים, מוצפנים כך שרק אתה יכול לקרוא אותם.");
        he("Remove this phone from your account too", "להסיר גם את הטלפון הזה מהחשבון");
        he("Find", "חיפוש");
        he("Can’t open reader view on this page.", "אי אפשר לפתוח תצוגת קריאה בדף הזה.");
        he("Added to home screen", "נוסף למסך הבית");
        he("Downloading {0}", "מוריד את {0}");
        he("This file can’t be downloaded here.", "אי אפשר להוריד את הקובץ הזה כאן.");
        he("{0} wants to know your location.", "{0} מבקש לדעת את המיקום שלך.");
        he("{0} wants to use your {1}.", "{0} מבקש להשתמש ב{1} שלך.");
        he("camera", "מצלמה");
        he("microphone", "מיקרופון");
        he("camera and microphone", "מצלמה ומיקרופון");
        he("Pull down to reload", "משיכה למטה לרענון");
        he("Long-press a tab to close it", "לחיצה ארוכה על כרטיסייה סוגרת אותה");
        he("{0} tabs", "{0} כרטיסיות");
        he("Open {0} in the app?", "לפתוח את {0} באפליקציה?");
    }
}
