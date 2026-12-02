# תשובות ל-Play Console (App content)

## Privacy policy
הכתובת הציבורית של `web/privacy.html` (אחרי מילוי תאריך ואימייל).

## Ads
Does your app contain ads? **Yes**
(כדאי לסמן Yes כבר מההתחלה, גם אם AdMob עוד לא מופעל, כי ספריית AdMob כלולה באפליקציה.)

## App access
All functionality is available without special access.

## Content rating (שאלון IARC)
- Category: **Game** (Puzzle / Word)
- אלימות, מין, שפה גסה, סמים, הימורים: **No** לכולם
- Does the app allow users to interact or exchange content? **No** (השיתוף הוא טקסט דרך אפליקציות חיצוניות)
- Shares user location? **No**
- Digital purchases? **No**
- צפוי לקבל דירוג: 3+ / Everyone

## Target audience and content
המשחק מתאים לכל הגילאים, אבל ההחלטה כאן משפיעה על הפרסומות:
- **מומלץ: 13 ומעלה** (13-15, 16-17, 18+). המשחק לא מיועד במיוחד לילדים, הפרסומות מלאות, והבדיקה של גוגל פשוטה יותר.
- אם בוחרים גם קבוצות גיל מתחת ל-13: חלה מדיניות Families. במקרה כזה משנים ב-`android/admob.properties`:
  `CHILD_DIRECTED=true` ו-`MAX_AD_RATING=G`, ומוסיפים ל-privacy.html פרטים על פרסום לילדים.
- Appeals to children? אם נשאלים: **No** (בחירה ב-13+).

## Data safety
Does your app collect or share any of the required user data types? **Yes** (בגלל AdMob)
Is all of the user data collected by your app encrypted in transit? **Yes**
Do you provide a way for users to request that their data is deleted? **No** (האפליקציה עצמה לא אוספת נתונים, נתוני המשחק נשמרים במכשיר בלבד)

סוגי מידע לסמן (Collected ו-Shared):
| סוג | Collected | Shared | מטרות |
|---|---|---|---|
| Location, Approximate location | Yes | Yes | Advertising or marketing, Analytics, Fraud prevention |
| App activity, App interactions | Yes | Yes | Advertising or marketing, Analytics |
| App info and performance, Diagnostics | Yes | Yes | Analytics, Fraud prevention |
| Device or other IDs | Yes | Yes | Advertising or marketing, Analytics, Fraud prevention |

לכל הסוגים: Processed ephemerally? **No**. Required or optional? **Required** (הם חלק מהצגת פרסומות).
ההנחיות הרשמיות של גוגל: https://developers.google.com/admob/android/privacy/play-data-disclosure

## Advertising ID
Does your app use advertising ID? **Yes**
Purpose: **Advertising or marketing**, **Analytics**

## Government apps / Financial features / Health / News
**No** לכולם.

## הגדרות נוספות
- App category: Game, Word
- Countries: ישראל (אפשר להוסיף מדינות עם דוברי עברית: ארה"ב, קנדה, בריטניה, צרפת ועוד)
- Pricing: Free
