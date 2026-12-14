import type { ThemeConfig } from 'antd'

/** Every value comes from DESIGN.md (BA chose direction A on 14/12/2026). Change DESIGN.md first. */
export const colors = {
  brand: '#F37021', // decoration only: bars, counters with dark text, the selected-menu stripe; never under white text
  primary: '#B04709',
  primaryBg: '#FFF1E8',
  text: '#1F2328',
  textSecondary: '#5B636E',
  line: '#E6E8EB',
  page: '#FAFAFA',
  muted: '#F1F2F4',
  success: '#1E7A3C', successBg: '#E8F5EC',
  warning: '#9A5B00', warningBg: '#FFF4DB',
  error: '#B42318', errorBg: '#FDECEA',
  info: '#1D5FA8', infoBg: '#E8F1FB',
  neutral: '#4B5563', neutralBg: '#F1F2F4',
}

export const theme: ThemeConfig = {
  token: {
    colorPrimary: colors.primary,
    // Darker on hover and press, so white text keeps its contrast.
    colorPrimaryHover: '#9A3D08',
    colorPrimaryActive: '#83340A',
    colorLink: colors.primary,
    colorLinkHover: '#9A3D08', // derived hover is 3.1:1
    colorPrimaryBorder: colors.primary, // antd draws its keyboard focus ring with this; derived one is 2.28:1
    colorSuccess: colors.success,
    colorWarning: colors.warning,
    colorError: colors.error,
    colorInfo: colors.info,
    // Tints from DESIGN.md 2; antd would derive muddy ones from the dark status colours above.
    colorSuccessBg: colors.successBg, colorSuccessBorder: '#B7DEC3',
    colorWarningBg: colors.warningBg, colorWarningBorder: '#F2D58E',
    colorErrorBg: colors.errorBg, colorErrorBorder: '#F4B8B2',
    colorInfoBg: colors.infoBg, colorInfoBorder: '#B5D0F0',
    colorText: colors.text,
    colorTextSecondary: colors.textSecondary,
    // antd's defaults (45% and 25% black) are 3.3:1 and 1.8:1; captions and placeholders must reach AA.
    colorTextDescription: colors.textSecondary,
    colorTextTertiary: colors.textSecondary,
    colorTextPlaceholder: '#6B7280',
    colorBorderSecondary: colors.line,
    colorBgLayout: colors.page,
    fontFamily: "'Be Vietnam Pro', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif",
    fontSize: 14,
    borderRadius: 8,
    borderRadiusLG: 10,
    borderRadiusSM: 4,
  },
  components: {
    Layout: { siderBg: '#fff', headerBg: '#fff', bodyBg: colors.page, headerHeight: 56, headerPadding: '0 24px' },
    Menu: {
      itemSelectedBg: colors.primaryBg, itemSelectedColor: colors.primary, itemColor: '#3A4048',
      itemHeight: 40, itemBorderRadius: 0, itemMarginInline: 0, activeBarBorderWidth: 0,
    },
    Card: { bodyPadding: 20, headerFontSize: 15 },
    Progress: { defaultColor: colors.brand, remainingColor: colors.muted },
    Table: { headerBg: '#fff', headerColor: colors.textSecondary, headerSplitColor: 'transparent' },
  },
}
