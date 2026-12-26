# Angular 22 migration
Target: Angular 22 stable. Run the official migrations one major at a time, not by manually changing package versions.
Use Node 18.19.1 or later in the Node 18 line for versions 16–19, then Node 22.22.3 or later in the Node 22 line for versions 20–22. Use a clean working tree and commit each successful migration.
```powershell
npm ci
npx ng update @angular/core@17 @angular/cli@17
npx ng update @angular/material@17
npx ng update @angular/core@18 @angular/cli@18
npx ng update @angular/material@18
npx ng update @angular/core@19 @angular/cli@19
npx ng update @angular/material@19
# Switch Node to 22.22.3+ here
npx ng update @angular/core@20 @angular/cli@20
npx ng update @angular/material@20
npx ng update @angular/core@21 @angular/cli@21
npx ng update @angular/material@21
npx ng update @angular/core@22 @angular/cli@22
npx ng update @angular/material@22
npm run build
```
Commit changes between update commands as required by the CLI. Resolve peer dependency errors rather than forcing updates. Verify the lockfile, TypeScript 6.0, templates, Material theme, proxy and authentication flows. This document is a migration plan, not an executed upgrade.
