(() => {
  const english = {
    title: 'Angin Screen | AirPlay & wireless microphone for TV',
    description: 'Mirror your iPhone, iPad, or Mac via AirPlay and stream your phone microphone with Listen mode on Google TV and Android TV. Free, open-source APK.',
    navigation: 'Main navigation',
    featuresNav: 'Features',
    previewNav: 'Screenshots',
    guideNav: 'How to install',
    language: 'Language',
    automatic: 'Automatic',
    platform: 'For Google TV and Android TV',
    headlineFirst: 'Screen & voice.',
    headlineSecond: 'On your TV.',
    intro: 'Mirror your iPhone, iPad, or Mac screen with built-in AirPlay, or turn your phone into a wireless TV microphone with Listen mode. Just connect to the same Wi-Fi network.',
    download: 'Download APK',
    guide: 'Installation guide',
    openSource: 'Free, ad-free, open source (GPLv3) · Latest v0.1.13',
    featuresHeading: 'Built for the living room',
    featuresIntro: 'Designed for TV remotes, lightweight to run, and powered completely over your local network with no external servers.',
    featureMirrorTitle: 'AirPlay Screen & Audio Mirroring',
    featureMirrorDesc: 'Cast your screen, videos, and music from iPhone, iPad, or Mac with no extra sender app required. Includes a Low-latency shortcut, optional PIN protection, and Smooth, Standard, and Quality presets for busy Wi-Fi.',
    featureListenTitle: 'Listen Mode (Low-Latency Wireless Microphone)',
    featureListenDesc: 'Scan the HTTPS QR code in the Listen tab to stream your phone microphone from Safari or any modern browser straight to the TV over fast WebSockets. Includes an Echo cancellation switch, screen wake lock, and auto-dim battery saver.',
    featureBackgroundTitle: 'Run in Background & In-App Updates',
    featureBackgroundDesc: 'Toggle the Run in background shortcut on the Overview or Listen tab so AirPlay and microphone streaming stay active while you use other TV apps. Check and install updates right from Settings.',
    previewHeading: 'On your TV',
    previewIntro: 'Full-screen 1080p interface tailored for Google TV and Android TV with clear D-pad focus highlights.',
    previewHomeAlt: 'Angin Screen Overview tab on TV showing Low-latency and Run in background shortcuts',
    previewHomeCaption: 'Overview — ready for AirPlay with Low-latency and Run in background shortcuts.',
    previewListenIdleAlt: 'Angin Screen Listen tab before starting a session',
    previewListenIdleCaption: 'Listen — quick step summary, Run in background shortcut, and Guide button.',
    previewListenActiveAlt: 'Angin Screen Listen tab active session showing local HTTPS QR code and 6-digit PIN',
    previewListenActiveCaption: 'Active Listen session — local HTTPS QR code, browser address, and 6-digit PIN.',
    previewGuideAlt: 'First-time setup Guide dialog showing certificate QR code while background QR is blurred',
    previewGuideCaption: 'Guide dialog — local certificate QR for iOS Safari with background QR blurred.',
    installation: 'Install directly on your TV',
    installationIntro: 'Use your TV remote to download and install Angin Screen once — future updates can be installed directly inside the app.',
    browserTitle: 'Open a browser on your TV',
    openBrowser: 'Use a browser that can download APKs, such as',
    downloadTitle: 'Download and install Angin Screen',
    enterAddress: 'Go to',
    selectDownload: ', then select',
    followPrompts: '. Open the downloaded file and follow the installation prompts on your TV.',
    mirrorTitle: 'Mirror your screen or start Listen',
    openAnginScreen: 'Open Angin Screen on the TV. To mirror your iPhone, iPad, or Mac, open',
    screenMirroring: 'Control Center → Screen Mirroring',
    selectAnginScreen: ', then select',
    enterPin: '. To use your phone as a microphone, switch to the Listen tab and scan the QR code shown on the TV.',
    help: 'Need help?',
    discoveryQuestion: 'Angin Screen does not appear in Screen Mirroring',
    discoveryAnswer: 'Keep Angin Screen open on the TV (or enable Run in background) and connect both devices to the same network. Use your main Wi-Fi network if a guest network isolates devices.',
    listenCertQuestion: 'Setting up the Listen microphone on iPhone or iPad for the first time',
    listenCertAnswer: 'In the Listen tab on your TV, press Start and open Guide to scan the local certificate QR code (or open its HTTP address) in Safari and download the profile. Install it in Settings → Profile Downloaded, and enable full trust in Settings → General → About → Certificate Trust Settings. After this one-time setup, simply scan the main HTTPS QR code on the TV anytime to start talking.',
    miracastQuestion: 'Does Angin Screen support Miracast (Android / Windows)?',
    miracastAnswer: 'No. Angin Screen focuses on AirPlay (for iPhone, iPad, and Mac) and browser-based Listen microphone streaming. If your TV has a built-in Miracast receiver, use the system screen mirroring feature.',
    permissionQuestion: 'The TV asks for permission to install or update the APK',
    permissionAnswer: 'Open Settings from the prompt, allow the browser (during first install) or Angin Screen (during in-app updates) to install apps, then continue the installation.',
    releases: 'Releases and source code'
  };

  const preferenceKey = 'angin-screen-language';
  const selector = document.getElementById('page-language');
  const translations = Array.from(document.querySelectorAll('[data-translate]'), element => {
    const attribute = element.dataset.translateAttribute;
    return {
      element,
      attribute,
      original: attribute ? element.getAttribute(attribute) : element.textContent,
      translation: english[element.dataset.translate]
    };
  });

  function browserLanguage() {
    for (const locale of (navigator.languages || []).concat(navigator.language || [])) {
      const language = locale.toLowerCase().split(/[-_]/)[0];
      if (language === 'id' || language === 'in') return 'id';
      if (language === 'en') return 'en';
    }
    return 'en';
  }

  function applyPreference(preference) {
    const language = preference === 'auto' ? browserLanguage() : preference;
    document.documentElement.lang = language;
    for (const {element, attribute, original, translation} of translations) {
      const value = language === 'en' && translation !== undefined ? translation : original;
      if (attribute) {
        element.setAttribute(attribute, value);
      } else {
        element.textContent = value;
      }
    }
  }

  let stored;
  try {
    stored = localStorage.getItem(preferenceKey);
  } catch {
    // Browser language still works when storage is unavailable.
  }
  selector.value = stored === 'id' || stored === 'en' ? stored : 'auto';
  applyPreference(selector.value);
  selector.hidden = false;

  selector.addEventListener('change', () => {
    applyPreference(selector.value);
    try {
      if (selector.value === 'auto') {
        localStorage.removeItem(preferenceKey);
      } else {
        localStorage.setItem(preferenceKey, selector.value);
      }
    } catch {
      // A manual choice still applies for the current page.
    }
  });

  window.addEventListener('languagechange', () => {
    if (selector.value === 'auto') applyPreference('auto');
  });
})();
