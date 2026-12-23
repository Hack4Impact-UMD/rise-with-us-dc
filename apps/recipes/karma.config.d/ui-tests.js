// For the tests that run the real screens: serve the app's strings, fonts and pictures where Compose looks for them,
// and give those tests longer than mocha's 2 s.
config.files.push({ pattern: config.basePath + "/kotlin/composeResources/**", included: false, served: true, watched: false });
config.proxies["/composeResources/"] = "/base/kotlin/composeResources/";
config.client.mocha = { timeout: 60000 };
