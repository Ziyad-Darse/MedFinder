# Contributing to MedFinder

## Branch strategy

- `main` is for stable, completed work. Do not push directly to it.
- `dev` is the shared integration branch. Contributor pull requests target `dev`.
- Contributors work on their own assigned branch based on the latest `dev`.
- The repository owner reviews and approves integration into `dev` and promotion to `main`.
- Do not create or push a branch on another contributor's behalf.

## Team assignments

| Contributor | GitHub username | Assigned branch | Responsibility |
|---|---|---|---|
| Ziyad Darse | `Ziyad-Darse` | `dev` | Owner, architecture, integration, and reviews |
| Asiya Ahmed Ibrahim | `asiya-ahmed-ibrahim` | `feature/java-backend` | Java backend |
| Duguma | `Duguma-04` | `feature/supabase` | Supabase and database |
| Siyane Tadesse Bekele | `SiyaneTadesseBekele` | `feature/mobile-app` | Mobile application |
| Dawit Shuma | `DawitShuma` | `docs/project-documentation` | Documentation and deployment |
| Sisay Merga | `Sisay-1234` | `feature/testing-sisay-v2` | Testing and quality assurance |

> **Final sprint transparency note:** All six team members' GitHub identities are verified and linked on `main`. Because the five other team members lacked computer access during the final sprint, PRs `#16`–`#20` were implemented centrally under the project-owner account (`Ziyad-Darse`) and transparently attributed to `Ziyad-Darse`. Historical genuine commits from every member remain intact on `main`.

## Clone and create your assigned branch

Use PowerShell from the directory where you keep your projects:

```powershell
git clone https://github.com/Ziyad-Darse/MedFinder.git
cd MedFinder
git switch dev
git pull origin dev
git switch -c feature/your-assigned-branch
```

In a fresh clone, this updates `dev` before your feature branch is created. For later updates, start with a clean worktree and use `git pull --ff-only origin dev` to avoid an unexpected merge commit. Replace the example branch with your assignment.

Before creating a branch, check whether its remote branch already exists:

```powershell
git fetch origin
git branch --list feature/your-assigned-branch
git ls-remote --heads origin feature/your-assigned-branch
```

If the branch already exists on `origin`, check it out instead of recreating it:

```powershell
git switch --track origin/feature/your-assigned-branch
```

If that local branch already exists, switch to it and update it with `git pull --ff-only`. Do not force-push or overwrite an existing contributor branch.

## Use your own GitHub identity

Authenticate with your own GitHub account and verify your commit identity before working:

```powershell
gh auth status
git config user.name
git config user.email
```

If needed, set your own local commit identity (use the name and verified email associated with your account):

```powershell
git config user.name "Your Name"
git config user.email "your-verified-github-email"
```

Do not impersonate another teammate, use another person's credentials, or share access tokens.

## Commit and push your branch

Review the worktree and stage only the files you intend to include:

```powershell
git status
git add <specific-files>
git diff --cached
git commit -m "Describe the change"
git push -u origin feature/your-assigned-branch
```

Do not use `git add .` as the default. Confirm the staged diff contains only your changes before committing.

## Open a pull request

- Open a pull request from your assigned branch into **`dev`**.
- Describe the change, assigned area, tests and results, database/security impact, and known limitations.
- Include screenshots for visible mobile/UI changes.
- Request review from the repository owner. Only the owner approves integration into `dev` or promotion to `main`.
- Do not open contributor pull requests directly into `main`.

## Keep your branch current and resolve conflicts safely

Start with a clean worktree. Merge the latest integration branch into your feature branch:

```powershell
git status --short
git fetch origin
git switch feature/your-assigned-branch
git merge origin/dev
```

Resolve conflicts carefully in your assigned area, inspect each resolved file, and run the relevant tests. Then stage only the resolved files, inspect `git diff --cached`, complete the merge commit if Git requires it, and push normally. If a conflict crosses another teammate's area or its intent is unclear, stop and coordinate with that teammate and the owner. Never use a destructive reset or force-push to hide a conflict.

## Testing and ownership boundaries

- Run the relevant tests, type checks, or builds before requesting review. Record the exact commands and results in the pull request.
- Do not modify another teammate's assigned area without coordinating with them and the owner first.
- Keep changes focused and explain any necessary cross-area work in the pull request.

## Security and generated files

Never commit:

- `.env` files, credentials, passwords, API keys, access tokens, or private keys.
- Database dumps, backups, or production data.
- APKs, logs, build outputs, compiled artifacts, dependency folders, or generated files.
- Personal information, real account identifiers, device serial numbers, or private test records.

Use placeholders in examples. Review `git status` and `git diff --cached` before every commit; if a secret or personal data may have been staged, stop and tell the owner rather than pushing it.
## Pre-Commit & Pull Request Checklist
- Pull the latest changes from `dev` (the integration branch) before editing files to avoid merge conflicts.
- Keep commits focused on a single feature, bug fix, or documentation update.
- Use clear commit prefixes (feat:, fix:, docs:, test:) so project history remains easy to review.
- Confirm that no .env files, API keys, or local IDE configuration changes are staged.
