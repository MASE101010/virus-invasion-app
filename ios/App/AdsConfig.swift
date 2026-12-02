import Foundation

/// =====================================================================
///  הגדרות AdMob ל-iOS: הקובץ היחיד שצריך לערוך כדי להפעיל פרסומות
/// =====================================================================
///  בגרסת Debug (בדיקות) תמיד מוצגות פרסומות בדיקה של גוגל, בלי קשר לקובץ הזה.
///  בגרסת Release (לחנות):
///    adsEnabled = false  -> אין פרסומות. "צפייה בפרסומת" נותנת את הפרס מיד.
///    adsEnabled = true   -> פרסומות אמיתיות. חובה להחליף את 4 המזהים למטה
///                           במזהים של אפליקציית ה-iOS מחשבון AdMob.
///
///  שימו לב: מזהי ה-iOS שונים לגמרי ממזהי האנדרואיד. צריך ליצור ב-AdMob
///  אפליקציה נוספת מסוג iOS, ובה 3 יחידות מודעה חדשות.
///
///  אם adsEnabled = true ונשארו מזהי בדיקה, האפליקציה נעצרת בהפעלה
///  עם הודעה ברורה, כדי שלא תעלה לחנות גרסה עם מזהי בדיקה.
/// =====================================================================
enum AdsConfig {

    static let adsEnabled = true

    /// מזהה האפליקציה (מכיל ~). נכתב גם ב-Info.plist תחת GADApplicationIdentifier
    static let appID = "ca-app-pub-4952145100186285~7046956663"

    /// מזהי יחידות מודעה (מכילים /)
    static let bannerID = "ca-app-pub-4952145100186285/6911225295"
    static let interstitialID = "ca-app-pub-4952145100186285/2998407159"
    static let rewardedID = "ca-app-pub-4952145100186285/5161536060"

    /// סוג יחידת הפרס ב-AdMob
    enum RewardedFormat { case rewarded, rewardedInterstitial }
    static let rewardedFormat: RewardedFormat = .rewarded

    /// דירוג תוכן מקסימלי לפרסומות: "G" / "PG" / "T" / "MA"
    static let maxAdContentRating = "PG"

    /// true רק אם בוחרים ב-App Store Connect קהל יעד שכולל ילדים מתחת ל-13
    static let childDirected = false

    // ---------------------------------------------------------------
    //  מכאן והלאה אין מה לערוך
    // ---------------------------------------------------------------

    /// מזהי הבדיקה הרשמיים של גוגל ל-iOS
    enum Test {
        static let appID = "ca-app-pub-3940256099942544~1458002511"
        static let banner = "ca-app-pub-3940256099942544/2435281174"
        static let interstitial = "ca-app-pub-3940256099942544/4411468910"
        static let rewarded = "ca-app-pub-3940256099942544/6978759866"
        static let rewardedInterstitial = "ca-app-pub-3940256099942544/6978759866"
    }

    private static let testPublisher = "ca-app-pub-3940256099942544"

    /// בבנייה לבדיקות תמיד מזהי בדיקה
    static var isDebugBuild: Bool {
        #if DEBUG
        return true
        #else
        return false
        #endif
    }

    static var effectiveAdsEnabled: Bool { isDebugBuild ? true : adsEnabled }

    static var effectiveBannerID: String { isDebugBuild ? Test.banner : bannerID }
    static var effectiveInterstitialID: String { isDebugBuild ? Test.interstitial : interstitialID }
    static var effectiveRewardedID: String {
        if isDebugBuild {
            return rewardedFormat == .rewardedInterstitial ? Test.rewardedInterstitial : Test.rewarded
        }
        return rewardedID
    }

    /// בדיקת שפיות שרצה בהפעלה: מזהים אמיתיים, בפורמט נכון, ותואמים ל-Info.plist
    static func validationError(infoPlistAppID: String?) -> String? {
        guard !isDebugBuild, adsEnabled else { return nil }

        let appPattern = #"^ca-app-pub-\d+~\d+$"#
        let unitPattern = #"^ca-app-pub-\d+/\d+$"#

        if appID.range(of: appPattern, options: .regularExpression) == nil {
            return "AdsConfig.appID לא תקין. הוא צריך להיראות כמו ca-app-pub-123~456 (עם ~)."
        }
        for (name, value) in [("bannerID", bannerID), ("interstitialID", interstitialID), ("rewardedID", rewardedID)] {
            if value.range(of: unitPattern, options: .regularExpression) == nil {
                return "AdsConfig.\(name) לא תקין. הוא צריך להיראות כמו ca-app-pub-123/456 (עם /)."
            }
        }
        let all = [appID, bannerID, interstitialID, rewardedID]
        if all.contains(where: { $0.hasPrefix(testPublisher) }) {
            return "adsEnabled = true אבל ב-AdsConfig.swift עדיין יש מזהי בדיקה. "
                + "החליפו את 4 המזהים במזהים של אפליקציית ה-iOS מחשבון AdMob, או החזירו adsEnabled = false."
        }
        if infoPlistAppID != appID {
            return "GADApplicationIdentifier ב-Info.plist (\(infoPlistAppID ?? "חסר")) לא זהה ל-AdsConfig.appID (\(appID)). "
                + "שני המקומות חייבים להכיל בדיוק את אותו מזהה."
        }
        return nil
    }
}
