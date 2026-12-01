const { withProjectBuildGradle } = require('expo/config-plugins');

module.exports = function withLinphone(config) {
  return withProjectBuildGradle(config, (config) => {
    const repoUrl = 'https://download.linphone.org/maven_repository';
    if (!config.modResults.contents.includes(repoUrl)) {
      config.modResults.contents += `\nallprojects {\n  repositories {\n    maven { url '${repoUrl}' }\n  }\n}\n`;
    }
    return config;
  });
};
