import UIKit
import AppTrackingTransparency
import GoogleMobileAds
import UserMessagingPlatform

/// כל הטיפול ב-AdMob ל-iOS: הסכמה (UMP + ATT), באנר, פרסומת מעבר ופרסומת פרס.
/// המזהים מגיעים מ-AdsConfig.swift.
final class AdsManager: NSObject {

    private unowned let presenter: GameViewController
    private let bannerContainer: UIView
    private let onBannerHeightChange: (CGFloat) -> Void
    private let onRewardResult: (String, Bool) -> Void
    private let onStateChange: (Bool, Bool) -> Void

    private var banner: BannerView?
    private var bannerWanted = false
    private var interstitial: InterstitialAd?
    private var rewarded: RewardedAd?
    private var rewardedInterstitial: RewardedInterstitialAd?

    private var interstitialRetries = 0
    private var rewardedRetries = 0
    private var sdkStarted = false

    /// איזו פרסומת מסך מלא מוצגת כרגע
    private enum Presenting { case interstitial, rewarded }
    private var presenting: Presenting?
    private var activeRewardRequest: String?
    private var rewardEarned = false

    private var isRewardedReady: Bool {
        guard AdsConfig.effectiveAdsEnabled else { return true }
        return rewarded != nil || rewardedInterstitial != nil
    }

    private var isPrivacyOptionsRequired: Bool {
        AdsConfig.effectiveAdsEnabled
            && ConsentInformation.shared.privacyOptionsRequirementStatus == .required
    }

    init(
        presenter: GameViewController,
        bannerContainer: UIView,
        onBannerHeightChange: @escaping (CGFloat) -> Void,
        onRewardResult: @escaping (String, Bool) -> Void,
        onStateChange: @escaping (Bool, Bool) -> Void
    ) {
        self.presenter = presenter
        self.bannerContainer = bannerContainer
        self.onBannerHeightChange = onBannerHeightChange
        self.onRewardResult = onRewardResult
        self.onStateChange = onStateChange
        super.init()
    }

    private func publishState() {
        onStateChange(isRewardedReady, isPrivacyOptionsRequired)
    }

    // MARK: - הפעלה והסכמה

    func start() {
        guard AdsConfig.effectiveAdsEnabled else {
            onBannerHeightChange(0)
            publishState()
            return
        }

        let parameters = RequestParameters()
        ConsentInformation.shared.requestConsentInfoUpdate(with: parameters) { [weak self] _ in
            guard let self else { return }
            ConsentForm.loadAndPresentIfRequired(from: self.presenter) { [weak self] _ in
                self?.requestTrackingPermissionThenStart()
            }
        }

        // אם כבר יש הסכמה מהפעלה קודמת, אפשר להתחיל מיד
        if ConsentInformation.shared.canRequestAds {
            requestTrackingPermissionThenStart()
        }
    }

    /// בקשת ATT נדרשת ב-iOS לפרסומות מותאמות אישית. חייבת לרוץ אחרי טופס ההסכמה.
    private func requestTrackingPermissionThenStart() {
        guard #available(iOS 14, *) else {
            startSDK()
            return
        }
        guard ATTrackingManager.trackingAuthorizationStatus == .notDetermined else {
            startSDK()
            return
        }
        // השהיה קצרה: בקשת ATT בזמן שהאפליקציה עדיין נפתחת לא מוצגת
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { [weak self] in
            ATTrackingManager.requestTrackingAuthorization { _ in
                DispatchQueue.main.async { self?.startSDK() }
            }
        }
    }

    private func startSDK() {
        guard !sdkStarted, ConsentInformation.shared.canRequestAds else { return }
        sdkStarted = true

        let configuration = MobileAds.shared.requestConfiguration
        Self.applyRating(AdsConfig.maxAdContentRating, to: configuration)
        if AdsConfig.childDirected {
            configuration.tagForChildDirectedTreatment = true
        }

        MobileAds.shared.start { [weak self] _ in
            DispatchQueue.main.async {
                guard let self else { return }
                self.loadBanner()
                self.loadInterstitial()
                self.loadRewarded()
            }
        }
    }

    /// בלי לנקוב בשם הטיפוס, שהשתנה בין גרסאות ה-SDK
    private static func applyRating(_ value: String, to configuration: RequestConfiguration) {
        switch value.uppercased() {
        case "G": configuration.maxAdContentRating = .general
        case "T": configuration.maxAdContentRating = .teen
        case "MA": configuration.maxAdContentRating = .matureAudience
        default: configuration.maxAdContentRating = .parentalGuidance
        }
    }

    private func request() -> Request { Request() }

    private func retryDelay(_ attempt: Int) -> TimeInterval {
        min(60, 5 * pow(2, Double(min(attempt, 4))))
    }

    // MARK: - באנר

    private func loadBanner() {
        let width = bannerContainer.bounds.width > 0
            ? bannerContainer.bounds.width
            : UIScreen.main.bounds.width

        let view = BannerView(adSize: currentOrientationAnchoredAdaptiveBanner(width: width))
        view.adUnitID = AdsConfig.effectiveBannerID
        view.rootViewController = presenter
        view.delegate = self
        view.translatesAutoresizingMaskIntoConstraints = false

        bannerContainer.subviews.forEach { $0.removeFromSuperview() }
        bannerContainer.addSubview(view)
        NSLayoutConstraint.activate([
            view.centerXAnchor.constraint(equalTo: bannerContainer.centerXAnchor),
            view.topAnchor.constraint(equalTo: bannerContainer.topAnchor)
        ])

        banner = view
        view.load(request())
    }

    func setBannerVisible(_ visible: Bool) {
        bannerWanted = visible
        guard AdsConfig.effectiveAdsEnabled else { return }
        applyBannerHeight()
    }

    private func applyBannerHeight() {
        guard let banner, bannerWanted, banner.superview != nil else {
            onBannerHeightChange(0)
            return
        }
        onBannerHeightChange(banner.adSize.size.height)
    }

    // MARK: - פרסומת מעבר

    private func loadInterstitial() {
        InterstitialAd.load(with: AdsConfig.effectiveInterstitialID, request: request()) { [weak self] ad, error in
            guard let self else { return }
            if let ad {
                ad.fullScreenContentDelegate = self
                self.interstitial = ad
                self.interstitialRetries = 0
                return
            }
            self.interstitial = nil
            let delay = self.retryDelay(self.interstitialRetries)
            self.interstitialRetries += 1
            DispatchQueue.main.asyncAfter(deadline: .now() + delay) { [weak self] in
                self?.loadInterstitial()
            }
        }
    }

    private var activeInterstitialRequest: String?

    func showInterstitial(requestId: String) {
        guard AdsConfig.effectiveAdsEnabled, presenting == nil, let ad = interstitial else {
            // No ad ready: the game continues right away
            onRewardResult(requestId, true)
            return
        }
        activeInterstitialRequest = requestId
        presenting = .interstitial
        ad.present(from: presenter.topPresentedViewController())
    }

    // MARK: - פרסומת פרס

    private func loadRewarded() {
        switch AdsConfig.rewardedFormat {
        case .rewardedInterstitial:
            RewardedInterstitialAd.load(with: AdsConfig.effectiveRewardedID, request: request()) { [weak self] ad, _ in
                guard let self else { return }
                if let ad {
                    ad.fullScreenContentDelegate = self
                    self.rewardedInterstitial = ad
                    self.rewardedLoaded()
                } else {
                    self.rewardedInterstitial = nil
                    self.rewardedFailed()
                }
            }
        case .rewarded:
            RewardedAd.load(with: AdsConfig.effectiveRewardedID, request: request()) { [weak self] ad, _ in
                guard let self else { return }
                if let ad {
                    ad.fullScreenContentDelegate = self
                    self.rewarded = ad
                    self.rewardedLoaded()
                } else {
                    self.rewarded = nil
                    self.rewardedFailed()
                }
            }
        }
    }

    private func rewardedLoaded() {
        rewardedRetries = 0
        publishState()
    }

    private func rewardedFailed() {
        publishState()
        let delay = retryDelay(rewardedRetries)
        rewardedRetries += 1
        DispatchQueue.main.asyncAfter(deadline: .now() + delay) { [weak self] in
            self?.loadRewarded()
        }
    }

    func showRewarded(requestId: String) {
        guard AdsConfig.effectiveAdsEnabled else {
            // בלי פרסומות: השחקן מקבל את הפרס מיד
            onRewardResult(requestId, true)
            return
        }
        guard presenting == nil, activeRewardRequest == nil else {
            onRewardResult(requestId, false)
            return
        }

        let host = presenter.topPresentedViewController()
        rewardEarned = false

        if let ad = rewardedInterstitial {
            activeRewardRequest = requestId
            presenting = .rewarded
            ad.present(from: host) { [weak self] in self?.rewardEarned = true }
        } else if let ad = rewarded {
            activeRewardRequest = requestId
            presenting = .rewarded
            ad.present(from: host) { [weak self] in self?.rewardEarned = true }
        } else {
            onRewardResult(requestId, false)
            loadRewarded()
        }
    }

    private func finishRewardedPresentation(earned: Bool) {
        presenting = nil
        rewarded = nil
        rewardedInterstitial = nil
        if let id = activeRewardRequest {
            activeRewardRequest = nil
            onRewardResult(id, earned)
        }
        publishState()
        loadRewarded()
    }

    // MARK: - הסכמה מחדש

    func showPrivacyOptions() {
        ConsentForm.presentPrivacyOptionsForm(from: presenter.topPresentedViewController()) { [weak self] _ in
            self?.publishState()
        }
    }
}

// MARK: - באנר

extension AdsManager: BannerViewDelegate {

    func bannerViewDidReceiveAd(_ bannerView: BannerView) {
        applyBannerHeight()
    }

    func bannerView(_ bannerView: BannerView, didFailToReceiveAdWithError error: Error) {
        onBannerHeightChange(0)
    }
}

// MARK: - פרסומות מסך מלא

extension AdsManager: FullScreenContentDelegate {

    func adDidDismissFullScreenContent(_ ad: FullScreenPresentingAd) {
        finishPresentation(earned: rewardEarned)
    }

    func ad(_ ad: FullScreenPresentingAd, didFailToPresentFullScreenContentWithError error: Error) {
        finishPresentation(earned: false)
    }

    private func finishPresentation(earned: Bool) {
        if presenting == .interstitial {
            presenting = nil
            interstitial = nil
            if let id = activeInterstitialRequest {
                activeInterstitialRequest = nil
                onRewardResult(id, true)
            }
            loadInterstitial()
            return
        }
        finishRewardedPresentation(earned: earned)
    }
}
