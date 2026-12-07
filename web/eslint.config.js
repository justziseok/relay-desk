import js from '@eslint/js'
import { createTypeScriptImportResolver } from 'eslint-import-resolver-typescript'
import importX from 'eslint-plugin-import-x'
import jsxA11y from 'eslint-plugin-jsx-a11y'
import react from 'eslint-plugin-react'
import reactHooks from 'eslint-plugin-react-hooks'
import globals from 'globals'
import tseslint from 'typescript-eslint'

const FRAMEWORK_IMPORTS = ['react', 'react-dom', 'react-dom/*', 'react-router', '@tanstack/*']

export default tseslint.config(
  { ignores: ['dist', 'coverage'] },
  js.configs.recommended,
  tseslint.configs.recommended,
  jsxA11y.flatConfigs.recommended,
  {
    files: ['**/*.{ts,tsx}'],
    languageOptions: {
      ecmaVersion: 2023,
      globals: { ...globals.browser, ...globals.node },
    },
    plugins: {
      import: importX,
      react,
      'react-hooks': reactHooks,
    },
    settings: {
      'import-x/resolver-next': [createTypeScriptImportResolver({ project: './tsconfig.app.json' })],
    },
    rules: {
      '@typescript-eslint/no-explicit-any': 'error',
      curly: ['error', 'all'],
      'no-console': 'error',
      'import/order': ['error', { alphabetize: { order: 'asc' } }],
      'react-hooks/rules-of-hooks': 'error',
      'react-hooks/exhaustive-deps': 'error',
      'react/no-danger': 'error',
      'import/no-restricted-paths': ['error', {
        zones: [
          { target: './src/features/*/domain/**', from: './src/features/*/@(presentation|application|infrastructure)/**' },
          { target: './src/features/*/application/**', from: './src/features/*/@(presentation|infrastructure)/**' },
          { target: './src/features/*/presentation/**', from: './src/features/*/infrastructure/**' },
        ],
      }],
      'no-restricted-imports': ['error', {
        patterns: [{ group: ['@/features/*/*'], message: '다른 기능은 @/features/<name>(index.ts)으로만 가져옵니다' }],
      }],
      'no-restricted-globals': ['error',
        { name: 'localStorage', message: 'localStorage는 core/와 infrastructure/에서만 씁니다' },
        { name: 'sessionStorage', message: 'sessionStorage는 core/와 infrastructure/에서만 씁니다' },
      ],
    },
  },
  {
    files: ['src/features/*/domain/**', 'src/features/*/application/**'],
    rules: {
      'no-restricted-imports': ['error', {
        paths: [],
        patterns: [
          { group: FRAMEWORK_IMPORTS, message: 'domain과 application은 React, 라우터, TanStack을 모릅니다' },
          { group: ['@/features/*/*'], message: '다른 기능은 @/features/<name>(index.ts)으로만 가져옵니다' },
        ],
      }],
    },
  },
  {
    files: ['src/core/**', 'src/features/*/infrastructure/**'],
    rules: { 'no-restricted-globals': 'off' },
  },
)
