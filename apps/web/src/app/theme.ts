import type { ThemeConfig } from 'antd';

export const infraCareTheme: ThemeConfig = {
  token: {
    colorPrimary: '#0C66E4',
    colorTextBase: '#172B4D',
    colorTextSecondary: '#44546F',
    colorBorder: '#DCDFE4',
    colorBgLayout: '#F7F8F9',
    colorBgContainer: '#FFFFFF',
    colorSuccess: '#1F845A',
    colorWarning: '#B38600',
    colorError: '#C9372C',
    colorInfo: '#0C66E4',
    borderRadius: 3,
    borderRadiusSM: 3,
    borderRadiusLG: 3,
    fontFamily:
      '"Segoe UI", system-ui, -apple-system, Roboto, "Helvetica Neue", Arial, sans-serif',
    fontSize: 14,
  },
  components: {
    Button: {
      borderRadius: 3,
      controlHeight: 30,
    },
    Input: {
      borderRadius: 3,
      controlHeight: 30,
    },
    Select: {
      borderRadius: 3,
      controlHeight: 30,
    },
    Card: {
      borderRadiusLG: 3,
      paddingLG: 14,
    },
    Table: {
      cellPaddingBlockSM: 6,
      cellPaddingInlineSM: 10,
      headerBg: '#F7F8F9',
      headerColor: '#44546F',
    },
  },
};
