# תשובות ל-App Store Connect

## App Privacy (תוויות הפרטיות)

השאלה הראשונה: Do you or your third-party partners collect data from this app? **Yes** (בגלל AdMob).

סוגי המידע לסמן:

| סוג מידע | איפה מסמנים | Linked to user | Used for tracking | מטרות |
|---|---|---|---|---|
| Identifiers, Device ID | Identifiers | No | **Yes** | Third-Party Advertising |
| Location, Coarse Location | Location | No | **Yes** | Third-Party Advertising |
| Usage Data, Product Interaction | Usage Data | No | **Yes** | Third-Party Advertising, Analytics |
| Usage Data, Advertising Data | Usage Data | No | **Yes** | Third-Party Advertising |
| Diagnostics, Crash Data | Diagnostics | No | No | App Functionality |
| Diagnostics, Performance Data | Diagnostics | No | No | App Functionality |

שאר הקטגוריות (Contact Info, Health, Financial Info, Contacts, User Content, Search History, Browsing History, Sensitive Info, Purchases): **לא לסמן**. האפליקציה לא אוספת אותן.

הנתונים האלה נאספים על ידי Google AdMob, לא על ידי האפליקציה. ההתקדמות במשחק נשמרת על המכשיר בלבד ואינה נשלחת לשום מקום.

ההנחיות הרשמיות של גוגל לסעיף הזה: https://developers.google.com/admob/ios/privacy/data-disclosure

## App Review Information

Sign-in required: **No**
Notes to reviewer (אפשר להעתיק):

> The game requires no account and no internet connection to play. All progress is stored on the device. Ads are served by Google AdMob. On first launch the app shows a consent form (Google UMP) and then the iOS App Tracking Transparency prompt; declining either is fully supported and the game works normally. The app is in Hebrew and reads right to left.

## Age Rating

בשאלון עונים **None** על כל סוגי התוכן: אין אלימות, אין תוכן מיני, אין שפה גסה, אין סמים, אין הימורים, אין אימה, אין תוכן רפואי.

שאלות נוספות:
- Unrestricted Web Access: **No**
- Gambling: **No**
- Contests: **No**
- Made for Kids: **No** (בחירה ב-Yes מחילה את כללי Kids Category, שאוסרים חלק מסוגי הפרסומות)

הדירוג הצפוי 4+. אם תגדירו את הפרסומות כלא מותאמות לילדים, אפל עשויה להעלות ל-12+ בגלל רשת הפרסום. זה תקין ולא דורש שינוי.

## Content Rights
Does your app contain, show, or access third-party content? **No**

## Export Compliance
Does your app use encryption? **No**
(כבר מוגדר ב-Info.plist תחת `ITSAppUsesNonExemptEncryption`, ולכן בדרך כלל לא תישאלו בכלל.)

## Advertising Identifier (IDFA)
Does this app use the Advertising Identifier (IDFA)? **Yes**

מסמנים:
- Serve advertisements within the app: **כן**
- Attribute this app installation to a previously served advertisement: **כן**
- Attribute an action taken within this app to a previously served advertisement: **כן**
- Limit Ad Tracking setting in iOS: **כן, מאשרים** (האפליקציה מכבדת את בחירת המשתמש)

## Pricing and Availability
Price: **Free**
Availability: ישראל ומדינות נוספות לפי בחירתכם

## שדות נוספים
Primary Category: Games, Word
Secondary Category: Games, Puzzle
Copyright: 2026 Sapir Productions Ltd.
