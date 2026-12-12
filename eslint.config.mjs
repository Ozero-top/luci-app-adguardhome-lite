// 前端静态检查：分片本身是同一 IIFE 的片段，单独检查会把跨分片的标识符报成未定义，
// 所以统一检查拼装后的产物 panel.js（由 tools/build_panel.py 生成）。
import globals from 'globals';

export default [
	{
		files: ['src/luci-app-adguardhome-lite/htdocs/luci-static/resources/adguardhome-lite/panel.js'],
		languageOptions: {
			ecmaVersion: 2020,
			sourceType: 'script',
			globals: {
				...globals.browser,
				L: 'readonly',
				// twin-bcrypt 由 LuCI 的资源加载器按需注入，面板里只做存在性判断
				TwinBcrypt: 'readonly'
			}
		},
		linterOptions: {
			reportUnusedDisableDirectives: true
		},
		rules: {
			'no-undef': 'error',
			// catch 里只做兜底、不读异常对象是常见写法（隐私模式 / 旧浏览器），不必逐条告警
			'no-unused-vars': ['warn', { args: 'none', caughtErrors: 'none' }],
			'no-redeclare': 'error',
			'no-dupe-keys': 'error',
			'no-dupe-args': 'error',
			'no-unreachable': 'error',
			'no-fallthrough': 'error',
			'no-self-assign': 'error',
			'no-constant-condition': 'warn',
			'no-empty': ['warn', { allowEmptyCatch: true }],
			'no-prototype-builtins': 'off',
			eqeqeq: ['warn', 'smart']
		}
	}
];
