module.exports = {
    extends: ['@jahia/eslint-config'],
    parserOptions: {
        ecmaVersion: 2022,
        sourceType: 'module',
        ecmaFeatures: {jsx: true}
    },
    env: {
        browser: true,
        node: true,
        es2022: true
    },
    settings: {
        react: {version: '18'}
    },
    rules: {
        'react/prop-types': 'off'
    }
};
