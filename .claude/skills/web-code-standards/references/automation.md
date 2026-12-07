# 자동 검사

규칙은 사람이 아니라 도구가 먼저 잡게 한다. `web/`을 만드는 첫 PR에서 아래를 함께 넣고, CI에서 `tsc --noEmit`, `eslint .`, `vitest run`을 돌린다.

- `tsc --noEmit` (`strict`, `noUncheckedIndexedAccess`)
- ESLint: `@typescript-eslint/no-explicit-any`, `curly`, `no-console`, `import/order`, `react-hooks/rules-of-hooks`, `react-hooks/exhaustive-deps`, `jsx-a11y/recommended`, `react/no-danger`
- 레이어 경계: `import/no-restricted-paths`

```js
'import/no-restricted-paths': ['error', {
  zones: [
    // domain은 다른 레이어를 모른다
    { target: './src/features/*/domain/**', from: './src/features/*/@(presentation|application|infrastructure)/**' },
    // application은 presentation·infrastructure를 모른다
    { target: './src/features/*/application/**', from: './src/features/*/@(presentation|infrastructure)/**' },
    // presentation은 infrastructure를 직접 쓰지 않는다. 어댑터는 core/di에서 주입받는다
    { target: './src/features/*/presentation/**', from: './src/features/*/infrastructure/**' },
  ],
}],
```

- 글롭은 minimatch 문법이다. 여러 폴더는 `@(a|b)`로 쓰고, 폴더 아래 파일까지 맞추려면 `/**`로 끝낸다. `(a|b)`나 `/**` 없는 폴더 경로는 아무것도 잡지 않는다. 이 규칙은 import 경로를 실제 파일로 풀어야 동작하므로 `eslint-import-resolver-typescript`를 resolver로 건다. ESLint 9에서는 `eslint-plugin-import-x`를 `import`라는 이름으로 등록해 규칙 이름을 그대로 쓴다(`web/eslint.config.js`).
- domain과 application에서 `react`, `react-dom`, `react-router`, `@tanstack/*` import를 금지하는 규칙(`no-restricted-imports`)도 함께 둔다.
- `localStorage`, `sessionStorage`를 `core/`와 `infrastructure/` 밖에서 쓰지 못하게 `no-restricted-globals`로 막는다.
- 다른 기능의 내부 파일을 import하지 못하게 `no-restricted-imports`의 `patterns`에 `@/features/*/*`를 넣는다. 기능 밖에서는 `@/features/<name>`(그 기능의 `index.ts`)만 허용한다.
