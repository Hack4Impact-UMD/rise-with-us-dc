import Dispatch
import FirebaseAppCheck
import FirebaseCore
import Shared

/// Proves to the key API (functions/) that a request comes from this app, with Apple's App Attest.
/// Release builds only: debug builds trade a debug token instead (DebugAppCheck in core/data).
/// The values match ApiEnvironment.PROD in core/data. They only name the project, so they aren't secret.
final class AppAttestTokens: NativeAppCheck {
    private lazy var appCheck: AppCheck = {
        AppCheck.setAppCheckProviderFactory(AppAttestFactory())
        let options = FirebaseOptions(
            googleAppID: "1:309747500902:ios:ada8f768da71694de4eaa7",
            gcmSenderID: "309747500902"
        )
        options.apiKey = "AIzaSyDLIkYYScQJsYAcSHpG95Buw3IRO-BBL94"
        options.projectID = "rise-dc-prod"
        FirebaseApp.configure(options: options)
        return AppCheck.appCheck()
    }()

    func fetchToken(callback: NativeAppCheckCallback) {
        // Always on the main queue: two threads asking first at once would set Firebase up twice, which crashes.
        DispatchQueue.main.async {
            // The SDK caches the token and renews it when it's about to expire.
            self.appCheck.token(forcingRefresh: false) { token, _ in
                callback.done(token: token?.token)
            }
        }
    }
}

private final class AppAttestFactory: NSObject, AppCheckProviderFactory {
    func createProvider(with app: FirebaseApp) -> AppCheckProvider? {
        AppAttestProvider(app: app)
    }
}
