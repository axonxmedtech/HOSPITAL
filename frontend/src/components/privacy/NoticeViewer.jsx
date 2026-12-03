import React from 'react';
import { noticeText } from '../../services/privacyService';

/** The patient privacy notice text in one language, plain text (never HTML), scrollable. */
const NoticeViewer = ({ notice, lang, className = 'max-h-64' }) => (
  <div
    className={`${className} overflow-y-auto whitespace-pre-wrap text-sm text-gray-800 border border-gray-200 rounded-lg p-3 bg-gray-50`}
    lang={lang === 'HI' ? 'hi' : lang === 'MR' ? 'mr' : 'en'}
  >
    {notice ? noticeText(notice, lang) : 'Loading notice…'}
  </div>
);

export default NoticeViewer;
