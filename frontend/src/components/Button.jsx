import React from 'react';

const Button = ({
  children,
  variant = 'primary',
  size = 'md',
  disabled = false,
  loading = false,
  icon,
  iconPosition = 'left',
  className = '',
  ...props
}) => {
  // One button system (audit 3.1): one primary colour (sky-700, the page-header action colour),
  // fixed heights per size so buttons beside each other and beside inputs line up
  // (sm 32px, md 40px = an input, lg 44px), and no hover jump.
  const baseClasses =
    'inline-flex items-center justify-center gap-2 font-medium rounded-lg whitespace-nowrap transition-colors duration-150 focus:outline-none focus:ring-2 focus:ring-offset-2 disabled:opacity-50 disabled:cursor-not-allowed';

  const variants = {
    primary: 'text-white bg-sky-700 border border-transparent hover:bg-sky-800 focus:ring-sky-500',
    secondary:
      'text-slate-700 bg-white border border-slate-300 hover:bg-slate-50 focus:ring-sky-500',
    outline: 'text-sky-700 bg-white border border-sky-300 hover:bg-sky-50 focus:ring-sky-500',
    danger: 'text-red-700 bg-white border border-red-300 hover:bg-red-50 focus:ring-red-500',
    success:
      'text-white bg-emerald-600 border border-transparent hover:bg-emerald-700 focus:ring-emerald-500',
    // Solid red only for the final "yes, delete" inside a confirmation.
    alert: 'text-white bg-red-600 border border-transparent hover:bg-red-700 focus:ring-red-500',
    ghost:
      'text-slate-600 bg-transparent border border-transparent hover:bg-slate-100 hover:text-slate-900 focus:ring-sky-500',
  };

  const sizes = {
    sm: 'h-8 px-3 text-sm',
    md: 'h-10 px-4 text-sm',
    lg: 'h-11 px-5 text-base',
    xl: 'h-12 px-6 text-base',
  };

  const iconSizes = {
    sm: 'w-4 h-4',
    md: 'w-4 h-4',
    lg: 'w-5 h-5',
    xl: 'w-6 h-6',
  };

  const classes = `${baseClasses} ${variants[variant]} ${sizes[size]} ${className}`;

  return (
    <button type="button" className={classes} disabled={disabled || loading} {...props}>
      {loading ? (
        <>
          <svg
            className="animate-spin -ml-1 mr-2 h-4 w-4 text-current"
            xmlns="http://www.w3.org/2000/svg"
            fill="none"
            viewBox="0 0 24 24"
          >
            <circle
              className="opacity-25"
              cx="12"
              cy="12"
              r="10"
              stroke="currentColor"
              strokeWidth="4"
            ></circle>
            <path
              className="opacity-75"
              fill="currentColor"
              d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4zm2 5.291A7.962 7.962 0 014 12H0c0 3.042 1.135 5.824 3 7.938l3-2.647z"
            ></path>
          </svg>
          Loading...
        </>
      ) : (
        <>
          {icon && iconPosition === 'left' && <span className={iconSizes[size]}>{icon}</span>}
          {children}
          {icon && iconPosition === 'right' && <span className={iconSizes[size]}>{icon}</span>}
        </>
      )}
    </button>
  );
};

export default Button;
