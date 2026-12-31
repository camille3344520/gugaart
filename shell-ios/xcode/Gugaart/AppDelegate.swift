

import GugaartShell
import UIKit

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        MainKt.registerBackgroundWork()
        return true
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: windowScene)

        window.backgroundColor = UIColor(named: "LaunchBackground") ?? .black
        window.rootViewController = RootViewController()
        window.makeKeyAndVisible()
        self.window = window
        open(connectionOptions.urlContexts)
    }


    func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
        open(URLContexts)
    }

    private func open(_ contexts: Set<UIOpenURLContext>) {
        for context in contexts {
            MainKt.openAddLink(url: context.url.absoluteString)
        }
    }
}



final class RootViewController: UIViewController, UIScrollViewDelegate {
    private let compose = MainKt.MainViewController()
    private let statusBarTap = UIScrollView()

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(named: "LaunchBackground") ?? .black
        addChild(compose)
        compose.view.frame = view.bounds
        compose.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(compose.view)
        compose.didMove(toParent: self)


        statusBarTap.frame = CGRect(x: -2, y: -2, width: 1, height: 1)
        statusBarTap.contentSize = CGSize(width: 1, height: 3)
        statusBarTap.contentOffset = CGPoint(x: 0, y: 1)
        statusBarTap.scrollsToTop = true
        statusBarTap.delegate = self
        view.addSubview(statusBarTap)
    }

    func scrollViewShouldScrollToTop(_ scrollView: UIScrollView) -> Bool {
        MainKt.onStatusBarTap()
        return false
    }


    override var supportedInterfaceOrientations: UIInterfaceOrientationMask {
        UIInterfaceOrientationMask(rawValue: UInt(IosPlayerKt.supportedOrientationsMask()))
    }


    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }
    override var prefersStatusBarHidden: Bool { IosPlayerKt.hideSystemBars() }
    override var prefersHomeIndicatorAutoHidden: Bool { IosPlayerKt.hideSystemBars() }
    override var childForStatusBarHidden: UIViewController? { nil }
    override var childForHomeIndicatorAutoHidden: UIViewController? { nil }
}
