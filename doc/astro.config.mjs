import { defineConfig } from 'astro/config';
import starlight from '@astrojs/starlight';

export default defineConfig({
  site: process.env.DOCS_SITE_URL,
  integrations: [starlight({
    title: 'Modux Access',
    description: 'User management and scoped permissions',
    social: [{ icon: 'github', label: 'GitHub', href: 'https://github.com/miguelperezcolom/modux-access' }],
    sidebar: [
      { label: 'Start here', items: ['index', 'quickstart', 'assignments'] },
      { label: 'Integration', items: ['claim', 'spring', 'inspector'] },
    ],
  })],
});
