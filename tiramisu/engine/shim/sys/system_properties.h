


#ifndef TIRAMISU_PROP_SHIM_H
#define TIRAMISU_PROP_SHIM_H

#define PROP_VALUE_MAX 92

static inline int __system_property_get(const char *name, char *value)
{
	(void)name;
	(void)value;
	return -1;
}

#endif
