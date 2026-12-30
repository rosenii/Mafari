#!/usr/bin/env bash
# CI 在构建前调用：versionCode +1；要发布 Release 且当前版本名的 tag 已存在时，versionName 进一位。
# 结果写回对应分支的 version 文件（先占号再构建，构建失败只是跳过一个 versionCode）。
# 环境变量：
#   BUMP_BRANCH  写回哪个分支
#   BUMP_NAME    true = 本次会发布 Release，需要时版本名进位
#   BUMP_TAG     tag 推送时传 tag 名，版本名直接用它
set -euo pipefail

get() { sed -n "s/^[[:space:]]*$1[[:space:]]*=[[:space:]]*//p" | head -1 | tr -d '[:space:]'; }

# v1.0.9 → v1.1.0，v1.9.9 → v2.0.0；保留 -canary 后缀
next_name() {
  [[ "$1" =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)(-canary)?$ ]] || { echo "::error::无法进位的版本名：$1" >&2; return 1; }
  local major=${BASH_REMATCH[1]} minor=${BASH_REMATCH[2]} patch=$((10#${BASH_REMATCH[3]} + 1)) suffix=${BASH_REMATCH[4]}
  if (( patch > 9 )); then patch=0; minor=$((10#$minor + 1)); fi
  if (( 10#$minor > 9 )); then minor=0; major=$((10#$major + 1)); fi
  echo "v$major.$minor.$patch$suffix"
}

# 0 = tag 已存在，1 = 不存在；查询本身失败则中止，避免覆盖已有发布
tag_exists() {
  local rc=0
  git ls-remote --exit-code --tags origin "refs/tags/$1" >/dev/null || rc=$?
  case $rc in
    0) return 0 ;;
    2) return 1 ;;
    *) echo "::error::查询 tag 失败" >&2; exit 1 ;;
  esac
}

work=$(mktemp -d)/wt
for attempt in 1 2 3 4 5; do
  git fetch -q --depth=1 origin "$BUMP_BRANCH"
  git worktree add -q --detach "$work" FETCH_HEAD
  file="$work/version"
  name=$(get versionName < "$file")
  code=$(get versionCode < "$file")
  [[ -n "$name" && "$code" =~ ^[0-9]+$ ]] || { echo "::error::version 文件缺少 versionName / versionCode"; exit 1; }

  # 取各构建分支里最大的 versionCode，避免不同分支发出重复或倒退的版本号
  for branch in main dual gecko fast; do
    git fetch -q --depth=1 origin "$branch" 2>/dev/null || continue
    other=$(git show FETCH_HEAD:version 2>/dev/null | get versionCode || true)
    if [[ "$other" =~ ^[0-9]+$ ]] && (( other > code )); then code=$other; fi
  done
  code=$((code + 1))

  if [[ -n "${BUMP_TAG:-}" ]]; then
    name=$BUMP_TAG
  elif [[ "${BUMP_NAME:-false}" == "true" ]]; then
    while tag_exists "$name"; do name=$(next_name "$name"); done
  fi

  sed -i -e "s/^versionName=.*/versionName=$name/" -e "s/^versionCode=.*/versionCode=$code/" "$file"
  git -C "$work" -c user.name="github-actions[bot]" -c user.email="41898282+github-actions[bot]@users.noreply.github.com" \
    commit -q -m "chore: version $name ($code) [skip ci]" version
  if git -C "$work" push -q origin "HEAD:refs/heads/$BUMP_BRANCH"; then
    cp "$file" version
    git worktree remove --force "$work"
    echo "version: $name ($code)"
    exit 0
  fi
  git worktree remove --force "$work"
  sleep $((attempt * 3))
done
echo "::error::写回 version 失败（检查分支保护，以及 Actions 是否有写权限）"
exit 1
