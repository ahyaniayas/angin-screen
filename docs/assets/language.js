(() => {
  const english = {
    title: 'Angin Screen | Apple screen mirroring for TV',
    description: 'Mirror your iPhone, iPad, or Mac on Google TV and Android TV. Download the free, open-source Angin Screen APK.',
    navigation: 'Main navigation',
    guideNav: 'How to install',
    language: 'Language',
    automatic: 'Automatic',
    platform: 'For Google TV and Android TV',
    headlineFirst: 'Your screen.',
    headlineSecond: 'On your TV.',
    intro: 'Mirror your iPhone, iPad, or Mac screen and audio using the built-in Screen Mirroring menu. Connect both devices to the same Wi-Fi network.',
    download: 'Download APK',
    guide: 'Installation guide',
    openSource: 'Free and open source',
    installation: 'Install directly on your TV',
    installationIntro: 'Use your TV remote to download and install Angin Screen.',
    browserTitle: 'Open a browser on your TV',
    openBrowser: 'Use a browser that can download APKs, such as',
    downloadTitle: 'Download and install Angin Screen',
    enterAddress: 'Go to',
    selectDownload: ', then select',
    followPrompts: '. Open the downloaded file and follow the installation prompts on your TV.',
    mirrorTitle: 'Select Angin Screen on your Apple device',
    openAnginScreen: 'Open Angin Screen on the TV. On your iPhone, iPad, or Mac, open',
    screenMirroring: 'Control Center → Screen Mirroring',
    selectAnginScreen: ', then select',
    enterPin: '. If prompted, enter the PIN shown on your TV.',
    help: 'Need help?',
    discoveryQuestion: 'Angin Screen does not appear in Screen Mirroring',
    discoveryAnswer: 'Keep Angin Screen open on the TV and connect both devices to the same network. Try the main Wi-Fi network if your guest network isolates devices.',
    permissionQuestion: 'The TV asks for permission to install the APK',
    permissionAnswer: 'Open Settings from the prompt, allow the app that opened the APK to install apps, then continue the installation.',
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
