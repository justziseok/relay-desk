# relay-desk 웹 디자인 기본값

사내 관리 도구입니다. 눈에 띄는 것보다 오래 봐도 피곤하지 않고, 숫자와 상태가 바로 읽히는 화면을 목표로 합니다. 값은 `src/index.css`의 shadcn/ui CSS 변수(neutral 기본 색, radix-nova 스타일)를 그대로 쓰고, 아래는 그 위에서 지키는 규칙입니다.

## 색

- 바탕과 글자는 회색 계열(`background`, `foreground`, `muted`)만 씁니다. 강조색은 `primary` 하나입니다.
- 상태 색은 뜻이 있을 때만 씁니다. 오류·차단은 `destructive`, 한도 80% 이상은 경고, 나머지는 회색입니다.
- 색만으로 상태를 전하지 않습니다. 글자나 아이콘을 함께 둡니다.
- 다크 모드는 shadcn 변수(`.dark`)를 따르고 따로 색을 만들지 않습니다.

## 글꼴

- 본문은 Geist Variable, 한글은 Apple SD Gothic Neo, Malgun Gothic 순서로 대체합니다(`--font-sans`).
- 크기는 Tailwind 단계만 씁니다. 본문 `text-sm`, 표 `text-sm`, 페이지 제목 `text-2xl font-semibold`, 보조 설명 `text-muted-foreground text-sm`.
- 토큰 수, 비용, 날짜처럼 자릿수를 비교하는 숫자는 `tabular-nums`로 맞춥니다.

## 간격

- Tailwind 4px 단계만 씁니다. 임의 값(`p-[13px]`)은 쓰지 않습니다.
- 페이지 바깥 여백 `p-6`, 섹션 사이 `gap-6`, 폼 필드 사이 `gap-4`, 버튼 안 아이콘과 글자 `gap-2`.
- 모서리는 `--radius`를 따릅니다. 카드·대화상자는 `rounded-xl`, 입력·버튼은 컴포넌트 기본값입니다.
