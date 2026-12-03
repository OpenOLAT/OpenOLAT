#!/bin/bash
#
# Compilescript for openolat-SASS-theme
# Can be included into eclipse-project-build (project-properties --> "Builders")
# 
# It compiles the whole directory and mostly  all changed files. 
# In the case it does not compile all files, it's helpful to delete the sass-cache (rm -r .sass-cache).
#
# usage:
# ./compiletheme.sh										# compile themes in the current directory
# ./compiletheme.sh /path/to/your/custom/theme			# compile themes in the given directory
# ./compiletheme.sh /path/to/your/custom/themedir		# compile all themes in the given directory
# ./compiletheme.sh -c /path/to/your/custom/themedir	# the same, without the table style warnings of client themes
#
# Exit code: 0 when all themes compile, otherwise the exit code of the last
# failed compile. A failed compile writes no error CSS (--no-error-css) and
# keeps the CSS file of before.
#
####
export SASS_PATH=.

# Configuration
STYLE=compressed
#STYLE=compact
#default update command for sass
UPDATECMD="--update"
# -c: hide the contrast warnings of the table styles of client themes
HIDE_TABLE_WARNINGS=false
# load path: light (SASS_PATH=. resolves "light/..." and "openolat/...")
LOAD_PATH="--load-path light"
# exit code of the script: the exit code of the last failed compile, 0 when all compile
RC=0
# the directory of the core themes light and openolat: the script runs in it
CORE_DIR=$(pwd -P)
# Minimum Dart Sass version: the theme colours use the colour space functions (since 1.79.0, OO-10000),
# the theme sources use the CSS if() syntax (since 1.95.0, 1.97.1 fixes a bug of that syntax)
SASS_MIN_VERSION="1.97.1"
# Reference Dart Sass version: the committed CSS of light, openolat and the client themes is compiled
# with it. Another version can write some values in another notation (e.g. -0 in place of 0), and the
# committed CSS changes on each compile with another version (themes.README, "Install SASS").
SASS_REF_VERSION="1.108.2"

# Stop when sass is missing or older than SASS_MIN_VERSION
checkSassVersion () {
	if ! command -v sass >/dev/null 2>&1;
	then
		echo "sass not found. Dart Sass $SASS_MIN_VERSION or later required, see themes.README" >&2
		exit 1
	fi
	SASS_VERSION=$(sass --version | awk '{print $1}')
	LOWEST=$(printf '%s\n%s\n' "$SASS_MIN_VERSION" "$SASS_VERSION" | sort -V | head -n 1)
	if [ "$LOWEST" != "$SASS_MIN_VERSION" ];
	then
		echo "Dart Sass $SASS_MIN_VERSION or later required, installed: $SASS_VERSION, see themes.README" >&2
		exit 1
	fi
	echo "Dart Sass $SASS_VERSION"
	if [ "$SASS_VERSION" != "$SASS_REF_VERSION" ];
	then
		echo "WARNING: Dart Sass $SASS_VERSION is not the reference version $SASS_REF_VERSION: the CSS can differ from the committed CSS, see themes.README" >&2
	fi
}

# Helper method to add theme to array
searchThemes () {
	if [ ! -z $1  ];
	then
	    if [ -f $1/theme.scss  ];
	    then
	    	doCompile $1
	    elif [ -d $1  ];
	    then
			for FILE in $1/*
			do
				searchThemes $FILE
			done
		fi
	fi
}

# The core themes light and openolat always show the table style warnings
isCoreTheme () {
	DIR=$(cd "$1" 2>/dev/null && pwd -P)
	[ "$DIR" = "$CORE_DIR/light" ] || [ "$DIR" = "$CORE_DIR/openolat" ]
}

# Removes the contrast warnings of the table styles from stderr: the line
# "WARNING: table styles: ..." with its stack trace and the blank line after it.
# All other warnings and errors stay.
filterTableWarnings () {
	awk '
		/^WARNING: table styles: / { skip = 1; next }
		skip && /^    / { next }
		skip && /^$/ { skip = 0; next }
		{ skip = 0; print; fflush() }
	'
}

# sass with --no-error-css deletes the CSS file of a failed compile. backupCss
# keeps the CSS files of the theme directory in memory (tar, base64), restoreCss
# writes back the files that sass deleted. Not in watch mode.
backupCss () {
	CSS_BACKUP=""
	if [ "$UPDATE" = "--watch" ]; then return; fi
	CSS_BACKUP=$(cd "$1" && find . -type f \( -name '*.css' -o -name '*.css.map' \) | tar -cf - -T - | base64)
}

restoreCss () {
	if [ -z "$CSS_BACKUP" ]; then return; fi
	printf '%s' "$CSS_BACKUP" | base64 --decode | tar -tf - | while IFS= read -r FILE;
	do
		if [ ! -f "$1/$FILE" ];
		then
			printf '%s' "$CSS_BACKUP" | base64 --decode | tar -xf - -C "$1" "$FILE"
			echo "Kept the CSS of before: $1/${FILE#./}" >&2
		fi
	done
	CSS_BACKUP=""
}

# Helper method to compile the theme
doCompile () {
	TARGET=$1
	UPDATE=$UPDATECMD
	if [ $1 = "."  ];
	then
		TARGET="light"
	if [[ "--watch" == $UPDATECMD && ! -z $THEMES ]]; then UPDATE="--update"; fi
	fi
	echo "Compiling SASS: $TARGET $STYLE"
	backupCss "$TARGET"
	if [ "$HIDE_TABLE_WARNINGS" = "true" ] && ! isCoreTheme "$TARGET";
	then
		echo "Table style contrast warnings hidden (-c)"
		# the exit code of sass, not of the filter
		{ sass --style $STYLE --no-error-css $UPDATE $TARGET:$TARGET $LOAD_PATH 2>&1 1>&3 3>&- | filterTableWarnings 1>&2; SASS_RC=${PIPESTATUS[0]}; } 3>&1
	else
		sass --style $STYLE --no-error-css $UPDATE $TARGET:$TARGET $LOAD_PATH
		SASS_RC=$?
	fi
	echo "sass --style $STYLE --no-error-css $UPDATE $TARGET:$TARGET $LOAD_PATH"
	restoreCss "$TARGET"
	if [ $SASS_RC -ne 0 ];
	then
		echo "FAILED (exit $SASS_RC): $TARGET" >&2
		RC=$SASS_RC
	fi
	echo "done"
}

control_c () {
	exit 130;
}

while getopts ":cfhw" opt; do
  case $opt in
    c)
      HIDE_TABLE_WARNINGS=true
      ;;
    f)
      UPDATECMD=""
      ;;
    w)
      UPDATECMD="--watch"
      ;;
    [h?])
      echo "Usage: $0 [-cfhw] <theme>"
      echo "  c      Hide the contrast warnings of the table styles (\"table styles: ...\") of client themes,"
      echo "         e.g. for a release build of all themes. light and openolat always show them"
      echo "  f      Update and recompile all Sass files, even if the CSS file is newer"
      echo "  h      Show this message"
      echo "  w      Watch theme for changes"
      exit 1
      ;;
  esac
done

shift $((OPTIND-1))
THEMES=$1

# handle ctrl-c
trap control_c SIGINT

checkSassVersion

# Add themes to compile from given path
doCompile ".";
searchThemes $THEMES;
echo "DONE"
exit $RC
