# Modux Access documentation

This is the Astro and Starlight source for the English guide. Use Node.js 24 and run the following from `doc/`.

```sh
npm ci
npm run dev
```

Open the URL printed by Astro. To test the static output, run `npm run build` and then `npm run preview`.

## Read the guide

- [Scope simulator](src/content/docs/index.mdx)
- [Local setup](src/content/docs/quickstart.md)
- [Role assignments](src/content/docs/assignments.md)
- [Bit positions and the perm claim](src/content/docs/claim.md)
- [Spring integration](src/content/docs/spring.md)
- [Token inspector](src/content/docs/inspector.md)

For a static host, select `doc` as the base directory, `npm run build` as the build command and `dist` as the publish directory. Set `DOCS_SITE_URL` to the final public origin when available so Astro can generate the sitemap. The documentation and the standalone token inspector deploy separately.
